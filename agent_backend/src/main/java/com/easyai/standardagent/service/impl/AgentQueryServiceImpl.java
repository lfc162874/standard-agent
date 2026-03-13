package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.agent.query.AgentEvidence;
import com.easyai.standardagent.agent.query.AgentFileMetadata;
import com.easyai.standardagent.agent.query.AgentIntent;
import com.easyai.standardagent.agent.query.AgentIntentDecision;
import com.easyai.standardagent.agent.query.AgentIntentRouter;
import com.easyai.standardagent.agent.query.AgentPromptBuilder;
import com.easyai.standardagent.agent.query.AgentQueryMode;
import com.easyai.standardagent.agent.query.AgentQueryProperties;
import com.easyai.standardagent.agent.query.AgentToolExecutor;
import com.easyai.standardagent.agent.query.AgentToolResult;
import com.easyai.standardagent.agent.query.AgentToolStatus;
import com.easyai.standardagent.agent.query.AgentToolTrace;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.Conversation;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.dto.AgentQueryStreamRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.modelhook.ModelHookContext;
import com.easyai.standardagent.modelhook.ModelHookManager;
import com.easyai.standardagent.repository.ConversationRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.AgentQueryService;
import com.easyai.standardagent.service.ConversationFileRelationService;
import com.easyai.standardagent.vo.AgentReferenceVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Agent 多PDF流式问答服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentQueryServiceImpl implements AgentQueryService {

    private final ModelHookManager modelHookManager;
    private final AgentIntentRouter agentIntentRouter;
    private final AgentToolExecutor agentToolExecutor;
    private final AgentPromptBuilder agentPromptBuilder;
    private final AgentQueryProperties agentQueryProperties;
    private final SysUserRepository sysUserRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationFileRelationService conversationFileRelationService;

    @Override
    public SseEmitter queryStream(AuthenticatedUser authenticatedUser, AgentQueryStreamRequest request) {
        // Step 1: 归一化请求参数（裁剪空白、设置默认 mode、限制 topK），
        // 避免后续流程分散处理参数合法性。
        String question = request.question().trim();
        AgentQueryMode requestMode = request.mode() == null ? AgentQueryMode.AUTO : request.mode();
        int topK = normalizeTopK(request.topK());

        // Step 2: 校验登录用户有效性；若用户被禁用/不存在会直接抛业务异常。
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        Long conversationId = request.conversationId();
        // Step 3: 若传入会话ID，校验会话归属并解析该会话绑定的模型名。
        String modelName = resolveConversationModel(user.getId(), conversationId);

        // Step 4: 构建无限时 SSE 通道，并异步执行主流程，避免阻塞 servlet 线程。
        SseEmitter emitter = new SseEmitter(0L);
        CompletableFuture.runAsync(() -> processStream(
            emitter,
            user,
            question,
            requestMode,
            request.fileIds(),
            conversationId,
            modelName,
            topK
        ));
        return emitter;
    }

    /**
     * query-stream 主执行流程。
     * 事件顺序（正常场景）：
     * start -> intent -> tool_trace(*) -> delta(*) -> references -> end
     * 异常场景：
     * error
     */
    private void processStream(SseEmitter emitter,
                               SysUser user,
                               String question,
                               AgentQueryMode requestMode,
                               List<Long> requestedFileIds,
                               Long conversationId,
                               String modelName,
                               int topK) {
        // 全链路收集 Tool 轨迹，最终用于 end 事件统计，同时前置实时推送给前端调试面板。
        List<AgentToolTrace> traces = new ArrayList<>();
        try {
            // Step 5: 发送 start 事件，告知前端本次请求已受理，并回显核心入参。
            Map<String, Object> startPayload = new LinkedHashMap<>();
            startPayload.put("question", question);
            startPayload.put("mode", requestMode.name());
            startPayload.put("topK", topK);
            startPayload.put("conversationId", conversationId);
            startPayload.put("requestedFileIds", requestedFileIds == null ? List.of() : requestedFileIds);
            sendEvent(emitter, "start", startPayload);

            // Step 6: 意图识别（规则优先，LLM 兜底），并将判定结果立即推送给前端。
            AgentIntentDecision intentDecision = agentIntentRouter.resolve(question, requestMode);
            sendEvent(emitter, "intent", Map.of(
                "intent", intentDecision.intent().name(),
                "source", intentDecision.source(),
                "reason", intentDecision.reason()
            ));

            // Step 7: 文件范围确定。
            // - 前端传 fileIds 时做权限/状态过滤；
            // - 未传时自动筛选当前用户可用文件。
            AgentToolResult<List<Long>> fileSearchResult = agentToolExecutor.fileSearch(user.getId(), requestedFileIds);
            List<Long> fileIds = fileSearchResult.data();
            appendTraceAndSend(emitter, traces, fileSearchResult.trace());
            // Step 8: 若请求绑定了 conversationId，则把“本次实际使用文件”写入会话-文件关系表。
            bindConversationFiles(conversationId, fileIds, emitter, traces);

            AgentIntent intent = intentDecision.intent();
            List<AgentEvidence> evidences = new ArrayList<>();
            Map<Long, AgentFileMetadata> metadataMap = Map.of();

            // Step 9: 按意图执行不同 Tool 编排策略。
            if (intent == AgentIntent.LOOKUP) {
                // LOOKUP 优先做精确内容定位（页码/关键词）。
                AgentToolResult<List<AgentEvidence>> lookupResult = agentToolExecutor.fileContentLookup(question, fileIds, topK);
                evidences = new ArrayList<>(lookupResult.data());
                appendTraceAndSend(emitter, traces, lookupResult.trace());
                // 若精确定位失败，回退到向量检索，保证可回答性。
                if (evidences.isEmpty()) {
                    AgentToolResult<List<AgentEvidence>> vectorResult = agentToolExecutor.fileVectorRetrieve(question, fileIds, topK);
                    evidences = new ArrayList<>(vectorResult.data());
                    appendTraceAndSend(emitter, traces, vectorResult.trace());
                }
            } else if (intent == AgentIntent.QA) {
                // QA 走语义检索主链路（内部已包含“向量为空 -> 关键词回退”机制）。
                AgentToolResult<List<AgentEvidence>> vectorResult = agentToolExecutor.fileVectorRetrieve(question, fileIds, topK);
                evidences = new ArrayList<>(vectorResult.data());
                appendTraceAndSend(emitter, traces, vectorResult.trace());
            } else {
                // SUMMARY / COMPARE：
                // 1) 适当放大召回条数，提升摘要和对比覆盖率；
                // 2) 读取文件元数据用于结构化输出。
                int expandedTopK = Math.min(30, topK * 2);
                AgentToolResult<List<AgentEvidence>> vectorResult = agentToolExecutor.fileVectorRetrieve(
                    question,
                    fileIds,
                    expandedTopK
                );
                evidences = new ArrayList<>(vectorResult.data());
                appendTraceAndSend(emitter, traces, vectorResult.trace());

                AgentToolResult<Map<Long, AgentFileMetadata>> metadataResult = agentToolExecutor.fileMetadataGet(fileIds);
                metadataMap = metadataResult.data();
                appendTraceAndSend(emitter, traces, metadataResult.trace());
            }

            // Step 10: 证据上下文装配（含预算裁剪），避免 prompt 超长。
            String evidenceContext = buildEvidenceContext(evidences);
            AgentToolTrace contextTrace = buildContextAssemblyTrace(evidences, evidenceContext);
            appendTraceAndSend(emitter, traces, contextTrace);
            // Step 11: 元数据文本装配（用于 SUMMARY/COMPARE 的背景描述）。
            String metadataContext = buildMetadataContext(metadataMap);

            // Step 12: 按意图模板生成最终 prompt。
            String prompt = agentPromptBuilder.buildPrompt(intent, question, evidenceContext, metadataContext);

            // Step 13: 统一走 ModelHook 流式生命周期：
            // - before: 记忆注入/RAG 等（按上下文配置）
            // - model: 增量生成
            // - after: 会话记忆写回
            ModelHookContext resultContext = modelHookManager.generateStream(ModelHookContext.builder()
                .conversationId(conversationId)
                .modelName(modelName)
                .userMessage(question)
                .prompt(prompt)
                .build(), chunk -> sendEvent(emitter, "delta", Map.of("content", chunk)));

            // 模型空回复视为异常，统一进入 error 事件分支。
            if (!StringUtils.hasText(resultContext.getAssistantMessage())) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型未返回有效内容");
            }

            // Step 14: 回传证据列表（用于前端展示“回答依据”）。
            List<AgentReferenceVo> references = toReferences(evidences);
            sendEvent(emitter, "references", Map.of("references", references));
            // Step 15: 发送结束事件，给前端一个稳定收尾信号。
            sendEvent(emitter, "end", Map.of(
                "done", true,
                "referenceCount", references.size(),
                "toolTraceCount", traces.size()
            ));
        } catch (Exception ex) {
            // 任意阶段异常都收敛到 error 事件，前端可统一提示并结束渲染。
            log.error("Agent 流式问答失败", ex);
            sendEventQuietly(emitter, "error", Map.of("message", buildErrorMessage(ex)));
        } finally {
            // 无论成功或失败都要主动 complete，避免前端连接悬挂。
            emitter.complete();
        }
    }

    /**
     * 统一追加并发送 tool_trace。
     * 这样每个 Tool 的执行结果都能实时回传，不需要等最终 end 才看到链路信息。
     */
    private void appendTraceAndSend(SseEmitter emitter, List<AgentToolTrace> traces, AgentToolTrace trace) {
        if (trace == null) {
            return;
        }
        traces.add(trace);
        sendEvent(emitter, "tool_trace", Map.of("trace", trace));
    }

    /**
     * 将会话与本次命中的文件建立关联。
     * 失败不影响主问答结果，只记录失败轨迹，保证主链路可用性优先。
     */
    private void bindConversationFiles(Long conversationId,
                                       List<Long> fileIds,
                                       SseEmitter emitter,
                                       List<AgentToolTrace> traces) {
        if (conversationId == null || CollectionUtils.isEmpty(fileIds)) {
            return;
        }
        long start = System.currentTimeMillis();
        try {
            conversationFileRelationService.bindFiles(conversationId, fileIds, "AGENT_QUERY");
            AgentToolTrace trace = new AgentToolTrace(
                "conversation_file_bind",
                AgentToolStatus.SUCCESS,
                System.currentTimeMillis() - start,
                Map.of("conversationId", conversationId, "fileCount", fileIds.size()),
                Map.of("boundCount", fileIds.size()),
                null,
                null,
                LocalDateTime.now()
            );
            appendTraceAndSend(emitter, traces, trace);
        } catch (Exception ex) {
            log.warn("会话文件关联写入失败。conversationId={}, reason={}", conversationId, ex.getMessage());
            AgentToolTrace trace = new AgentToolTrace(
                "conversation_file_bind",
                AgentToolStatus.FAILED,
                System.currentTimeMillis() - start,
                Map.of("conversationId", conversationId, "fileCount", fileIds.size()),
                Map.of("fallbackApplied", true),
                null,
                buildErrorMessage(ex),
                LocalDateTime.now()
            );
            appendTraceAndSend(emitter, traces, trace);
        }
    }

    /**
     * 将证据列表转换为可注入 Prompt 的文本块，并按字符预算裁剪。
     */
    private String buildEvidenceContext(List<AgentEvidence> evidences) {
        if (CollectionUtils.isEmpty(evidences)) {
            return "未检索到可用证据。";
        }

        int budget = Math.max(2000, agentQueryProperties.getMaxContextChars());
        List<AgentEvidence> sorted = evidences.stream()
            .sorted(Comparator.comparing(AgentEvidence::score, Comparator.nullsLast(Double::compareTo)).reversed())
            .toList();

        StringBuilder builder = new StringBuilder();
        int seq = 0;
        for (AgentEvidence evidence : sorted) {
            if (evidence == null || !StringUtils.hasText(evidence.content())) {
                continue;
            }
            seq++;
            String block = """
                【证据%s】
                文件：%s
                页码：%s
                分片ID：%s
                得分：%s
                内容：%s

                """.formatted(
                seq,
                safeText(evidence.fileName(), "未知文件"),
                evidence.pageNo() == null ? "-" : evidence.pageNo(),
                safeText(evidence.chunkId(), "-"),
                evidence.score() == null ? "-" : String.format("%.4f", evidence.score()),
                evidence.content().trim()
            );
            if (builder.length() + block.length() > budget) {
                break;
            }
            builder.append(block);
        }

        String text = builder.toString().trim();
        return StringUtils.hasText(text) ? text : "未检索到可用证据。";
    }

    /**
     * 构造上下文装配阶段的 trace。
     * 用于说明是否发生“证据裁剪”降级。
     */
    private AgentToolTrace buildContextAssemblyTrace(List<AgentEvidence> evidences, String evidenceContext) {
        int total = CollectionUtils.isEmpty(evidences) ? 0 : evidences.size();
        int contextChars = evidenceContext == null ? 0 : evidenceContext.length();
        int maxContextChars = Math.max(2000, agentQueryProperties.getMaxContextChars());

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("evidenceCount", total);
        request.put("maxContextChars", maxContextChars);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("contextChars", contextChars);
        result.put("usedEvidenceCount", estimateEvidenceCount(evidenceContext));

        boolean trimmed = total > estimateEvidenceCount(evidenceContext);
        return new AgentToolTrace(
            "context_assembly",
            trimmed ? AgentToolStatus.DEGRADED : AgentToolStatus.SUCCESS,
            0L,
            request,
            result,
            trimmed ? "上下文超过预算，已按优先级裁剪" : null,
            null,
            LocalDateTime.now()
        );
    }

    /**
     * 统计上下文中实际使用了多少条证据（按“【证据”标记计数）。
     */
    private int estimateEvidenceCount(String evidenceContext) {
        if (!StringUtils.hasText(evidenceContext)) {
            return 0;
        }
        int count = 0;
        int idx = 0;
        while (idx >= 0) {
            idx = evidenceContext.indexOf("【证据", idx);
            if (idx >= 0) {
                count++;
                idx = idx + 1;
            }
        }
        return count;
    }

    /**
     * 将元数据 Map 转为可读文本，供 Prompt 引导模型输出更结构化答案。
     */
    private String buildMetadataContext(Map<Long, AgentFileMetadata> metadataMap) {
        if (metadataMap == null || metadataMap.isEmpty()) {
            return "无";
        }
        StringBuilder builder = new StringBuilder();
        for (AgentFileMetadata metadata : metadataMap.values()) {
            if (metadata == null) {
                continue;
            }
            builder.append("- 文件ID=").append(metadata.fileId())
                .append("，文件名=").append(safeText(metadata.fileName(), "-"))
                .append("，解析引擎=").append(safeText(metadata.parseEngine(), "-"))
                .append("，页数=").append(metadata.pageCount() == null ? "-" : metadata.pageCount())
                .append("，解析时间=").append(metadata.parseTime() == null ? "-" : metadata.parseTime())
                .append('\n');
        }
        String text = builder.toString().trim();
        return StringUtils.hasText(text) ? text : "无";
    }

    /**
     * 将内部证据对象映射为前端接口返回结构。
     */
    private List<AgentReferenceVo> toReferences(List<AgentEvidence> evidences) {
        if (CollectionUtils.isEmpty(evidences)) {
            return List.of();
        }
        return evidences.stream()
            .filter(item -> item != null && item.fileId() != null && StringUtils.hasText(item.content()))
            .map(item -> new AgentReferenceVo(
                item.fileId(),
                item.fileName(),
                item.pageNo(),
                item.chunkId(),
                item.score(),
                item.content()
            ))
            .toList();
    }

    /**
     * 校验登录用户合法性（存在 + 启用状态）。
     */
    private SysUser requireAuthenticatedUser(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = sysUserRepository.selectById(authenticatedUser.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户已禁用");
        }
        return user;
    }

    /**
     * 解析并校验会话模型：
     * - 不传 conversationId：返回 null，走系统默认模型；
     * - 传了 conversationId：必须校验会话归属。
     */
    private String resolveConversationModel(Long userId, Long conversationId) {
        if (conversationId == null) {
            return null;
        }
        Conversation conversation = conversationRepository.selectOne(
            new LambdaQueryWrapper<Conversation>()
                .eq(Conversation::getId, conversationId)
                .eq(Conversation::getUserId, userId)
                .eq(Conversation::getDeleted, 0)
        );
        if (conversation == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "会话不存在或无权限访问");
        }
        return conversation.getModelName();
    }

    /**
     * 归一化 topK，统一收敛到配置范围内。
     */
    private int normalizeTopK(Integer topK) {
        int configured = Math.max(1, agentQueryProperties.getDefaultTopK());
        int maxTopK = Math.max(configured, agentQueryProperties.getMaxTopK());
        if (topK == null || topK <= 0) {
            return configured;
        }
        return Math.min(topK, maxTopK);
    }

    /**
     * SSE 事件发送统一出口。
     */
    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "SSE 输出失败：" + ex.getMessage());
        }
    }

    /**
     * “尽力发送”版本，避免 error 事件二次异常导致 finally 中断。
     */
    private void sendEventQuietly(SseEmitter emitter, String eventName, Object data) {
        try {
            sendEvent(emitter, eventName, data);
        } catch (Exception ignore) {
            log.debug("SSE error 事件发送失败，忽略。event={}", eventName);
        }
    }

    /**
     * 构造可回传给前端的安全错误信息，避免过长堆栈内容外泄。
     */
    private String buildErrorMessage(Exception ex) {
        if (ex == null || !StringUtils.hasText(ex.getMessage())) {
            return "Agent 流式问答失败";
        }
        String message = ex.getMessage().replaceAll("\\s+", " ").trim();
        if (message.length() <= 200) {
            return message;
        }
        return message.substring(0, 200) + "...";
    }

    /**
     * 字段兜底：空值替换为默认文本，避免输出出现 null。
     */
    private String safeText(String text, String defaultValue) {
        return StringUtils.hasText(text) ? text.trim() : defaultValue;
    }
}
