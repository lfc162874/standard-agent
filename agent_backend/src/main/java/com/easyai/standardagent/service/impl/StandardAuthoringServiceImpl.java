package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.agent.query.AgentEvidence;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.AgentFile;
import com.easyai.standardagent.domain.StandardAuthorAgentTrace;
import com.easyai.standardagent.domain.StandardAuthorExport;
import com.easyai.standardagent.domain.StandardAuthorReference;
import com.easyai.standardagent.domain.StandardAuthorSection;
import com.easyai.standardagent.domain.StandardAuthorTask;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.dto.StandardAuthorTaskCreateRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.fileparse.FileParseStatus;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.StandardAuthorAgentTraceRepository;
import com.easyai.standardagent.repository.StandardAuthorExportRepository;
import com.easyai.standardagent.repository.StandardAuthorReferenceRepository;
import com.easyai.standardagent.repository.StandardAuthorSectionRepository;
import com.easyai.standardagent.repository.StandardAuthorTaskRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.StandardAuthoringService;
import com.easyai.standardagent.standardauthoring.StandardAuthorExportStatus;
import com.easyai.standardagent.standardauthoring.StandardAuthorSectionStatus;
import com.easyai.standardagent.standardauthoring.StandardAuthorTaskMessage;
import com.easyai.standardagent.standardauthoring.StandardAuthorTaskStatus;
import com.easyai.standardagent.standardauthoring.StandardAuthoringExportStorage;
import com.easyai.standardagent.standardauthoring.StandardAuthoringGraphRunner;
import com.easyai.standardagent.standardauthoring.StandardAuthoringProperties;
import com.easyai.standardagent.standardauthoring.StandardAuthoringTraceRecorder;
import com.easyai.standardagent.standardauthoring.model.StandardSectionExecutionResult;
import com.easyai.standardagent.standardauthoring.model.StandardTocSection;
import com.easyai.standardagent.vo.StandardAuthorAgentTraceVo;
import com.easyai.standardagent.vo.StandardAuthorCancelVo;
import com.easyai.standardagent.vo.StandardAuthorExportVo;
import com.easyai.standardagent.vo.StandardAuthorReferenceItemVo;
import com.easyai.standardagent.vo.StandardAuthorSectionDetailVo;
import com.easyai.standardagent.vo.StandardAuthorSectionItemVo;
import com.easyai.standardagent.vo.StandardAuthorTaskCreateVo;
import com.easyai.standardagent.vo.StandardAuthorTaskDetailVo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 标准编写服务实现。
 * 负责任务创建、查询、Kafka投递与消费执行全链路。
 *
 * <p>职责分工：
 * 1) 对外接口能力：创建任务/查详情/查章节/导出/取消/SSE进度。
 * 2) 异步执行编排：消费 Kafka 后驱动多智能体各阶段执行。
 * 3) 状态与数据落库：统一维护 task/section/reference/export 四类数据。
 * 4) 失败收口与降级：统一打 FAILED，避免任务“卡中间态”。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StandardAuthoringServiceImpl implements StandardAuthoringService {

    private static final long KAFKA_SEND_TIMEOUT_SECONDS = 8L;
    private static final int AGENT_TRACE_SSE_BATCH_SIZE = 200;
    private static final TypeReference<List<Long>> LONG_LIST_TYPE = new TypeReference<>() {
    };

    private final StandardAuthorTaskRepository standardAuthorTaskRepository;
    private final StandardAuthorSectionRepository standardAuthorSectionRepository;
    private final StandardAuthorReferenceRepository standardAuthorReferenceRepository;
    private final StandardAuthorExportRepository standardAuthorExportRepository;
    private final StandardAuthorAgentTraceRepository standardAuthorAgentTraceRepository;
    private final AgentFileRepository agentFileRepository;
    private final SysUserRepository sysUserRepository;
    private final StandardAuthoringGraphRunner graphRunner;
    private final StandardAuthoringTraceRecorder traceRecorder;
    private final StandardAuthoringExportStorage exportStorage;
    private final StandardAuthoringProperties standardAuthoringProperties;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${spring.ai.dashscope.chat.options.model:qwen3.5-plus}")
    private String defaultModelName;

    @Override
    @Transactional
    public StandardAuthorTaskCreateVo createTask(AuthenticatedUser authenticatedUser, StandardAuthorTaskCreateRequest request) {
        // 模块级开关，便于灰度/应急下线。
        ensureModuleEnabled();
        // 鉴权与用户状态校验。
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        // 文件范围校验：仅允许当前用户、且已解析成功的文件进入任务上下文。
        List<Long> fileIds = validateAndNormalizeFileIds(user.getId(), request.fileIds());
        LocalDateTime now = LocalDateTime.now();

        // 创建任务主记录。创建接口只负责“落库+入队”，不做耗时生成。
        StandardAuthorTask task = new StandardAuthorTask();
        task.setTaskNo(buildTaskNo());
        task.setUserId(user.getId());
        task.setTopic(request.topic().trim());
        task.setIndustry(request.industry().trim());
        task.setStandardType(request.standardType().trim());
        task.setMode(normalizeMode(request.mode()));
        task.setConversationId(request.conversationId());
        task.setFileIdsJson(writeJsonQuietly(fileIds));
        task.setAutoExportWord(Boolean.FALSE.equals(request.autoExportWord()) ? 0 : 1);
        task.setModelName(defaultModelName);
        task.setStatus(StandardAuthorTaskStatus.PENDING.name());
        task.setCurrentNode("WAITING_DISPATCH");
        task.setProgressPercent(0);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        task.setIsDeleted(0);
        standardAuthorTaskRepository.insert(task);

        // 事务提交后再发 Kafka，避免出现“消息已发但DB回滚”的不一致。
        dispatchTaskMessageAfterCommit(new StandardAuthorTaskMessage(task.getId(), task.getTaskNo(), StandardAuthorTaskMessage.TYPE_FULL));

        return new StandardAuthorTaskCreateVo(task.getTaskNo(), task.getStatus(), task.getProgressPercent(), now);
    }

    @Override
    @Transactional(readOnly = true)
    public StandardAuthorTaskDetailVo getTask(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        StandardAuthorTask task = requireTask(user.getId(), taskNo);
        return toTaskDetailVo(task);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StandardAuthorSectionItemVo> listSections(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        requireTask(user.getId(), taskNo);

        List<StandardAuthorSection> rows = standardAuthorSectionRepository.selectList(
            new LambdaQueryWrapper<StandardAuthorSection>()
                .eq(StandardAuthorSection::getTaskNo, taskNo)
                .eq(StandardAuthorSection::getIsDeleted, 0)
                .orderByAsc(StandardAuthorSection::getSortNo)
                .orderByAsc(StandardAuthorSection::getId)
        );

        List<StandardAuthorSectionItemVo> result = new ArrayList<>(rows.size());
        for (StandardAuthorSection row : rows) {
            result.add(new StandardAuthorSectionItemVo(
                row.getSectionNo(),
                row.getSectionTitle(),
                row.getStatus(),
                safeInt(row.getWordCount()),
                row.getUpdatedAt()
            ));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public StandardAuthorSectionDetailVo getSectionDetail(AuthenticatedUser authenticatedUser, String taskNo, String sectionNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        requireTask(user.getId(), taskNo);

        StandardAuthorSection section = standardAuthorSectionRepository.selectOne(
            new LambdaQueryWrapper<StandardAuthorSection>()
                .eq(StandardAuthorSection::getTaskNo, taskNo)
                .eq(StandardAuthorSection::getSectionNo, sectionNo)
                .eq(StandardAuthorSection::getIsDeleted, 0)
                .last("limit 1")
        );
        if (section == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "章节不存在: " + sectionNo);
        }

        List<StandardAuthorReference> references = standardAuthorReferenceRepository.selectList(
            new LambdaQueryWrapper<StandardAuthorReference>()
                .eq(StandardAuthorReference::getTaskNo, taskNo)
                .eq(StandardAuthorReference::getSectionNo, sectionNo)
                .eq(StandardAuthorReference::getIsDeleted, 0)
                .orderByDesc(StandardAuthorReference::getScore)
                .orderByAsc(StandardAuthorReference::getId)
        );

        List<StandardAuthorReferenceItemVo> refVos = new ArrayList<>(references.size());
        for (StandardAuthorReference item : references) {
            refVos.add(new StandardAuthorReferenceItemVo(
                item.getRefType(),
                item.getRefSource(),
                item.getRefId(),
                item.getRefName(),
                item.getRefUri(),
                item.getQuoteText(),
                item.getScore(),
                item.getPageNo(),
                item.getChunkId()
            ));
        }

        return new StandardAuthorSectionDetailVo(
            section.getTaskNo(),
            section.getSectionNo(),
            section.getSectionTitle(),
            section.getStatus(),
            section.getContentMd(),
            refVos,
            section.getUpdatedAt()
        );
    }

    @Override
    @Transactional
    public StandardAuthorExportVo triggerExport(AuthenticatedUser authenticatedUser, String taskNo) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        StandardAuthorTask task = requireTask(user.getId(), taskNo);
        if (!StringUtils.hasText(task.getComposedDocumentJson())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "任务尚未生成可导出的文稿");
        }

        StandardAuthorExport export = ensureExportRow(taskNo, buildExportFileName(task.getTopic()), StandardAuthorExportStatus.PENDING.name());
        dispatchTaskMessageAfterCommit(new StandardAuthorTaskMessage(task.getId(), task.getTaskNo(), StandardAuthorTaskMessage.TYPE_EXPORT_ONLY));
        return toExportVo(export);
    }

    @Override
    @Transactional(readOnly = true)
    public StandardAuthorExportVo getExport(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        requireTask(user.getId(), taskNo);

        StandardAuthorExport export = standardAuthorExportRepository.selectOne(
            new LambdaQueryWrapper<StandardAuthorExport>()
                .eq(StandardAuthorExport::getTaskNo, taskNo)
                .eq(StandardAuthorExport::getIsDeleted, 0)
                .last("limit 1")
        );
        if (export == null) {
            return new StandardAuthorExportVo(taskNo, null, null, 0L, StandardAuthorExportStatus.PENDING.name(), null, null);
        }
        return toExportVo(export);
    }

    @Override
    @Transactional
    public StandardAuthorCancelVo cancelTask(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        StandardAuthorTask task = requireTask(user.getId(), taskNo);

        if (StandardAuthorTaskStatus.SUCCESS.name().equals(task.getStatus())
            || StandardAuthorTaskStatus.FAILED.name().equals(task.getStatus())
            || StandardAuthorTaskStatus.CANCELED.name().equals(task.getStatus())) {
            return new StandardAuthorCancelVo(taskNo, StandardAuthorTaskStatus.CANCELED.name().equals(task.getStatus()));
        }

        LocalDateTime now = LocalDateTime.now();
        task.setStatus(StandardAuthorTaskStatus.CANCELED.name());
        task.setCurrentNode("CANCELED_BY_USER");
        task.setFinishedAt(now);
        task.setUpdatedAt(now);
        task.setErrorMessage("任务已由用户取消");
        standardAuthorTaskRepository.updateById(task);
        return new StandardAuthorCancelVo(taskNo, true);
    }

    @Override
    @Transactional(readOnly = true)
    public SseEmitter streamTask(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        requireTask(user.getId(), taskNo);

        // SSE 使用异步推送线程，避免占用 Web 请求线程。
        SseEmitter emitter = new SseEmitter(0L);
        CompletableFuture.runAsync(() -> streamTaskInternal(user.getId(), taskNo, emitter));
        return emitter;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StandardAuthorAgentTraceVo> listAgentTraces(AuthenticatedUser authenticatedUser, String taskNo) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        requireTask(user.getId(), taskNo);

        List<StandardAuthorAgentTrace> traces = standardAuthorAgentTraceRepository.selectList(
            new LambdaQueryWrapper<StandardAuthorAgentTrace>()
                .eq(StandardAuthorAgentTrace::getTaskNo, taskNo)
                .eq(StandardAuthorAgentTrace::getIsDeleted, 0)
                .orderByAsc(StandardAuthorAgentTrace::getId)
        );

        List<StandardAuthorAgentTraceVo> result = new ArrayList<>(traces.size());
        for (StandardAuthorAgentTrace trace : traces) {
            result.add(toAgentTraceVo(trace));
        }
        return result;
    }

    @Override
    public void consumeTaskMessage(String payload) {
        // Kafka 消费总入口：先解析消息，再按 messageType 路由执行。
        StandardAuthorTaskMessage message;
        try {
            message = parseTaskMessage(payload);
        } catch (Exception ex) {
            log.error("标准编写任务消息解析失败，payload={}", payload, ex);
            return;
        }
        if (message == null || message.taskId() == null) {
            log.warn("【标准编写消费】消息为空或taskId缺失，payload={}", payload);
            return;
        }

        try {
            if (StandardAuthorTaskMessage.TYPE_EXPORT_ONLY.equalsIgnoreCase(message.messageType())) {
                // 导出补偿任务：仅执行导出阶段。
                runExportOnlyTask(message.taskId());
                return;
            }
            // 全流程任务：执行完整多智能体工作流。
            runFullTask(message.taskId());
        } catch (Exception ex) {
            log.error("标准编写任务消费执行失败。taskId={}, taskNo={}", message.taskId(), message.taskNo(), ex);
            markTaskFailed(message.taskId(), "Kafka 消费处理失败: " + ex.getMessage());
        }
    }

    /**
     * SSE 推送任务进度：
     * 1) 固定事件顺序：start -> progress/section/agent_trace(多次) -> end；
     * 2) 对同内容快照做去重，减少前端重复渲染；
     * 3) 达到任务超时阈值后主动结束连接，避免长连接泄漏。
     *
     * <p>实现要点：
     * 1) 每秒轮询一次任务与章节统计。
     * 2) progress/section 事件使用 fingerprint 去重，仅推送变化内容。
     * 3) agent_trace 使用 id 游标增量推送，避免重复发送。
     * 4) 任务进入 SUCCESS/FAILED/CANCELED 任一终态即结束推送。
     */
    private void streamTaskInternal(Long userId, String taskNo, SseEmitter emitter) {
        long startedAtMillis = System.currentTimeMillis();
        long maxDurationMillis = Math.max(300L, (long) standardAuthoringProperties.getTaskTimeoutSeconds() + 120L) * 1000L;

        String lastTaskFingerprint = null;
        String lastSectionFingerprint = null;
        long lastTraceId = 0L;
        AtomicBoolean disconnected = new AtomicBoolean(false);

        // 连接生命周期监听：只要客户端关闭/超时/异常，立即标记断开，后续轮询提前退出。
        emitter.onCompletion(() -> disconnected.set(true));
        emitter.onTimeout(() -> disconnected.set(true));
        emitter.onError(ex -> disconnected.set(true));
        try {
            // 连接建立即发送 start 事件，前端可据此切换到“已订阅”状态。
            sendEvent(emitter, "start", Map.of(
                "taskNo", taskNo,
                "message", "标准编写任务进度订阅已建立"
            ));

            while (true) {
                // 客户端已断开时，结束推送线程，避免继续写流触发 Broken pipe。
                if (disconnected.get()) {
                    return;
                }

                // 每次轮询都以 taskNo + userId 查询，避免越权订阅。
                StandardAuthorTask task = standardAuthorTaskRepository.selectOne(
                    new LambdaQueryWrapper<StandardAuthorTask>()
                        .eq(StandardAuthorTask::getTaskNo, taskNo)
                        .eq(StandardAuthorTask::getUserId, userId)
                        .eq(StandardAuthorTask::getIsDeleted, 0)
                        .last("limit 1")
                );
                if (task == null) {
                    sendEvent(emitter, "error", Map.of("message", "任务不存在或无权限访问"));
                    return;
                }

                // 任务级快照事件：状态、当前节点、进度等。
                Map<String, Object> taskPayload = buildTaskProgressPayload(task);
                String taskFingerprint = taskPayload.toString();
                if (!taskFingerprint.equals(lastTaskFingerprint)) {
                    sendEvent(emitter, "progress", taskPayload);
                    lastTaskFingerprint = taskFingerprint;
                }

                // 章节级快照事件：总数、成功/运行/失败/待处理统计。
                Map<String, Object> sectionPayload = buildSectionProgressPayload(taskNo);
                String sectionFingerprint = sectionPayload.toString();
                if (!sectionFingerprint.equals(lastSectionFingerprint)) {
                    sendEvent(emitter, "section", sectionPayload);
                    lastSectionFingerprint = sectionFingerprint;
                }

                // 智能体运行轨迹事件：按id游标增量推送，前端可实时展示“每个Agent在做什么”。
                List<StandardAuthorAgentTrace> traceRows = listAgentTracesAfterId(taskNo, lastTraceId, AGENT_TRACE_SSE_BATCH_SIZE);
                for (StandardAuthorAgentTrace trace : traceRows) {
                    sendEvent(emitter, "agent_trace", Map.of("trace", toAgentTraceVo(trace)));
                    if (trace.getId() != null && trace.getId() > lastTraceId) {
                        lastTraceId = trace.getId();
                    }
                }

                // 终态立即结束推送，避免无意义轮询。
                if (isFinalTaskStatus(task.getStatus())) {
                    sendEvent(emitter, "end", Map.of(
                        "taskNo", taskNo,
                        "status", task.getStatus(),
                        "done", true
                    ));
                    return;
                }

                // 防止长连接无限存活造成资源泄漏。
                if (System.currentTimeMillis() - startedAtMillis > maxDurationMillis) {
                    sendEvent(emitter, "error", Map.of("message", "任务进度订阅超时，请重新连接"));
                    return;
                }

                TimeUnit.SECONDS.sleep(1L);
            }
        } catch (SseClientDisconnectedException ex) {
            // 客户端主动关闭连接属于正常场景，避免污染错误日志。
            log.info("标准编写SSE客户端已断开，结束推送。taskNo={}, reason={}", taskNo, simplifyExceptionMessage(ex));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            sendEventQuietly(emitter, "error", Map.of("message", "任务进度订阅被中断"));
        } catch (Exception ex) {
            if (isClientDisconnected(ex)) {
                log.info("标准编写SSE连接已关闭，结束推送。taskNo={}, reason={}", taskNo, simplifyExceptionMessage(ex));
                return;
            }
            log.error("标准编写任务进度推送失败。taskNo={}", taskNo, ex);
            sendEventQuietly(emitter, "error", Map.of("message", "任务进度推送异常: " + simplifyExceptionMessage(ex)));
        } finally {
            emitter.complete();
        }
    }

    private Map<String, Object> buildTaskProgressPayload(StandardAuthorTask task) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskNo", task.getTaskNo());
        payload.put("status", task.getStatus());
        payload.put("currentNode", task.getCurrentNode());
        payload.put("progressPercent", safeInt(task.getProgressPercent()));
        payload.put("errorMessage", task.getErrorMessage());
        payload.put("updatedAt", task.getUpdatedAt());
        payload.put("finishedAt", task.getFinishedAt());
        return payload;
    }

    private Map<String, Object> buildSectionProgressPayload(String taskNo) {
        List<StandardAuthorSection> sections = standardAuthorSectionRepository.selectList(
            new LambdaQueryWrapper<StandardAuthorSection>()
                .eq(StandardAuthorSection::getTaskNo, taskNo)
                .eq(StandardAuthorSection::getIsDeleted, 0)
                .orderByAsc(StandardAuthorSection::getSortNo)
                .orderByAsc(StandardAuthorSection::getId)
        );

        int total = sections.size();
        int success = 0;
        int running = 0;
        int failed = 0;
        int pending = 0;
        for (StandardAuthorSection section : sections) {
            String status = section == null || !StringUtils.hasText(section.getStatus())
                ? StandardAuthorSectionStatus.PENDING.name()
                : section.getStatus().trim().toUpperCase(Locale.ROOT);
            switch (status) {
                case "SUCCESS" -> success++;
                case "RUNNING" -> running++;
                case "FAILED" -> failed++;
                default -> pending++;
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskNo", taskNo);
        payload.put("total", total);
        payload.put("success", success);
        payload.put("running", running);
        payload.put("failed", failed);
        payload.put("pending", pending);
        return payload;
    }

    /**
     * 按轨迹ID增量读取智能体轨迹，用于 SSE 推送。
     */
    private List<StandardAuthorAgentTrace> listAgentTracesAfterId(String taskNo, long lastTraceId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return standardAuthorAgentTraceRepository.selectList(
            new LambdaQueryWrapper<StandardAuthorAgentTrace>()
                .eq(StandardAuthorAgentTrace::getTaskNo, taskNo)
                .eq(StandardAuthorAgentTrace::getIsDeleted, 0)
                .gt(StandardAuthorAgentTrace::getId, lastTraceId)
                .orderByAsc(StandardAuthorAgentTrace::getId)
                .last("limit " + safeLimit)
        );
    }

    private boolean isFinalTaskStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return false;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        return StandardAuthorTaskStatus.SUCCESS.name().equals(normalized)
            || StandardAuthorTaskStatus.FAILED.name().equals(normalized)
            || StandardAuthorTaskStatus.CANCELED.name().equals(normalized);
    }

    private void runFullTask(Long taskId) {
        // 读取任务快照并做前置校验，防止重复消费或脏任务执行。
        StandardAuthorTask task = standardAuthorTaskRepository.selectById(taskId);
        if (task == null || safeInt(task.getIsDeleted()) == 1) {
            log.warn("【标准编写执行】任务不存在或已删除。taskId={}", taskId);
            return;
        }
        if (!StandardAuthorTaskStatus.PENDING.name().equals(task.getStatus())) {
            log.info("【标准编写执行】任务状态不是PENDING，跳过重复执行。taskNo={}, status={}", task.getTaskNo(), task.getStatus());
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        updateTaskStatus(task, StandardAuthorTaskStatus.PLANNING, "PlanAgent", 5, now, null);

        try {
            // 使用 Spring AI Alibaba Graph 一次性执行 Plan -> Toc -> Section -> Review -> Compose 全流程。
            List<Long> requestedFileIds = parseFileIds(task.getFileIdsJson());
            StandardAuthoringGraphRunner.StandardAuthoringWorkflowResult workflowResult =
                graphRunner.runAuthoringWorkflow(task, requestedFileIds);

            List<StandardTocSection> tocSections = workflowResult.tocSections();
            Map<String, StandardSectionExecutionResult> sectionResultMap = workflowResult.sectionResultMap();
            String reviewReport = workflowResult.reviewReport();
            String composedDocumentJson = workflowResult.composedDocumentJson();

            // 目录落库，便于前端实时查看目录。
            task.setOutlineJson(writeJsonQuietly(tocSections));
            task.setUpdatedAt(LocalDateTime.now());
            standardAuthorTaskRepository.updateById(task);
            // 初始化章节骨架，确保并行生成前有可视化占位。
            upsertSectionSkeletonRows(task.getTaskNo(), tocSections);

            // 阶段3：章节并行写作 Agent（结果由 Graph 输出统一回填）。
            updateTaskStatus(task, StandardAuthorTaskStatus.WRITING, "SectionParallelAgent", 15, null, null);
            // 回写章节正文和证据引用。
            saveSectionResults(task.getTaskNo(), sectionResultMap);

            // 阶段4：校对 Agent。
            updateTaskStatus(task, StandardAuthorTaskStatus.REVIEWING, "ReviewAgent", 72, null, null);
            task.setReviewReportJson(limitLongText(reviewReport));
            task.setUpdatedAt(LocalDateTime.now());
            standardAuthorTaskRepository.updateById(task);

            // 阶段5：编排 Agent，组装整稿 JSON。
            updateTaskStatus(task, StandardAuthorTaskStatus.COMPOSING, "ComposeAgent", 85, null, null);
            task.setComposedDocumentJson(limitLongText(composedDocumentJson));
            task.setUpdatedAt(LocalDateTime.now());
            standardAuthorTaskRepository.updateById(task);

            // 阶段6：导出 Agent（按开关决定是否自动导出）。
            if (safeInt(task.getAutoExportWord()) == 1) {
                updateTaskStatus(task, StandardAuthorTaskStatus.EXPORTING, "ExportAgent", 92, null, null);
                StandardAuthorAgentTrace exportTrace = traceRecorder.start(
                    task.getTaskNo(),
                    "export_agent",
                    "ExportAgent",
                    "EXPORT",
                    null,
                    null,
                    "fileName=" + buildExportFileName(task.getTopic()),
                    buildExportThinkingSnapshot(
                        "导出Word文档",
                        "准备导出记录并上传OSS",
                        "待执行"
                    )
                );
                try {
                    runExportInternal(task);
                    traceRecorder.success(
                        exportTrace,
                        "导出成功，已生成并上传Word文件",
                        buildExportThinkingSnapshot(
                            "导出Word文档",
                            "生成 docx 并上传到对象存储",
                            "成功"
                        )
                    );
                } catch (Exception ex) {
                    traceRecorder.fail(
                        exportTrace,
                        ex.getMessage(),
                        buildExportThinkingSnapshot(
                            "导出Word文档",
                            "生成 docx 或上传时失败",
                            "失败: " + simplifyExceptionMessage(ex)
                        )
                    );
                    throw ex;
                }
            }

            // 全流程结束，标记成功。
            updateTaskStatus(task, StandardAuthorTaskStatus.SUCCESS, "DONE", 100, null, LocalDateTime.now());
        } catch (Exception ex) {
            // 任一阶段异常统一进入 FAILED，保留错误信息用于排障。
            log.error("标准编写任务执行失败。taskNo={}", task.getTaskNo(), ex);
            markTaskFailed(task.getId(), ex.getMessage());
        }
    }

    /**
     * 导出补偿执行：只执行 Export 阶段，不重复执行多智能体写作流程。
     * 典型场景：章节与编排已完成，但导出时网络或存储异常，触发二次导出。
     */
    private void runExportOnlyTask(Long taskId) {
        StandardAuthorTask task = standardAuthorTaskRepository.selectById(taskId);
        if (task == null || safeInt(task.getIsDeleted()) == 1) {
            return;
        }
        if (!StringUtils.hasText(task.getComposedDocumentJson())) {
            markTaskFailed(taskId, "导出失败：缺少编排文稿");
            return;
        }

        try {
            // 导出进度不回退：按当前进度和90取最大值，保证进度单调递增。
            updateTaskStatus(task, StandardAuthorTaskStatus.EXPORTING, "ExportAgent", Math.max(90, safeInt(task.getProgressPercent())), null, null);
            StandardAuthorAgentTrace exportTrace = traceRecorder.start(
                task.getTaskNo(),
                "export_agent",
                "ExportAgent",
                "EXPORT",
                null,
                null,
                "fileName=" + buildExportFileName(task.getTopic()),
                buildExportThinkingSnapshot(
                    "导出补偿任务",
                    "补偿执行导出阶段",
                    "待执行"
                )
            );
            try {
                runExportInternal(task);
                traceRecorder.success(
                    exportTrace,
                    "导出补偿成功，Word文件已生成",
                    buildExportThinkingSnapshot(
                        "导出补偿任务",
                        "补偿生成 docx 并上传对象存储",
                        "成功"
                    )
                );
            } catch (Exception ex) {
                traceRecorder.fail(
                    exportTrace,
                    ex.getMessage(),
                    buildExportThinkingSnapshot(
                        "导出补偿任务",
                        "补偿导出失败",
                        "失败: " + simplifyExceptionMessage(ex)
                    )
                );
                throw ex;
            }
            // 导出补偿执行不强制覆盖已有 SUCCESS 状态；若任务此前未成功，则补写成功。
            if (!StandardAuthorTaskStatus.SUCCESS.name().equals(task.getStatus())) {
                updateTaskStatus(task, StandardAuthorTaskStatus.SUCCESS, "DONE", 100, null, LocalDateTime.now());
            }
        } catch (Exception ex) {
            log.error("标准编写导出任务执行失败。taskNo={}", task.getTaskNo(), ex);
            markTaskFailed(task.getId(), ex.getMessage());
        }
    }

    /**
     * ExportAgent 实际执行：
     * 1) 准备导出记录；
     * 2) 生成 docx；
     * 3) 上传 OSS/本地并更新导出状态。
     *
     * <p>该方法对上层透明：调用方只关心“导出成功/失败”，
     * 不需要感知文档生成和存储实现细节。
     */
    private void runExportInternal(StandardAuthorTask task) {
        StandardAuthorExport export = ensureExportRow(task.getTaskNo(), buildExportFileName(task.getTopic()), StandardAuthorExportStatus.RUNNING.name());
        byte[] fileBytes = buildDocxBytes(task);

        String objectKey = buildExportObjectKey(task.getTaskNo(), export.getFileName());
        String ossUrl = exportStorage.upload(objectKey, fileBytes);

        export.setStatus(StandardAuthorExportStatus.SUCCESS.name());
        export.setOssUrl(ossUrl);
        export.setFileSize((long) fileBytes.length);
        export.setErrorMessage(null);
        export.setUpdatedAt(LocalDateTime.now());
        standardAuthorExportRepository.updateById(export);
    }

    /**
     * 确保导出记录存在且状态正确。
     * 若记录已存在则复用并更新，避免同任务重复插入。
     * 数据库层面保持“一任务一导出记录”的幂等语义。
     */
    private StandardAuthorExport ensureExportRow(String taskNo, String fileName, String targetStatus) {
        StandardAuthorExport export = standardAuthorExportRepository.selectOne(
            new LambdaQueryWrapper<StandardAuthorExport>()
                .eq(StandardAuthorExport::getTaskNo, taskNo)
                .eq(StandardAuthorExport::getIsDeleted, 0)
                .last("limit 1")
        );

        LocalDateTime now = LocalDateTime.now();
        if (export == null) {
            export = new StandardAuthorExport();
            export.setTaskNo(taskNo);
            export.setFileName(fileName);
            export.setFileType("docx");
            export.setStatus(targetStatus);
            export.setFileSize(0L);
            export.setCreatedAt(now);
            export.setUpdatedAt(now);
            export.setIsDeleted(0);
            standardAuthorExportRepository.insert(export);
            return export;
        }

        export.setFileName(fileName);
        export.setStatus(targetStatus);
        export.setUpdatedAt(now);
        standardAuthorExportRepository.updateById(export);
        return export;
    }

    /**
     * 把 Compose 阶段生成的 JSON 文稿转为 Word。
     * 当前采用基础排版：标题 + 章节标题 + 分行正文。
     *
     * <p>导出输入约定：
     * 1) 根节点字段：title, sections。
     * 2) sections 内字段：sectionNo, sectionTitle, content。
     * 若字段缺失会按 fallback 规则兜底，避免导出直接失败。
     */
    private byte[] buildDocxBytes(StandardAuthorTask task) {
        String composedDocumentJson = task.getComposedDocumentJson();
        if (!StringUtils.hasText(composedDocumentJson)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "导出文稿为空");
        }

        try {
            JsonNode root = objectMapper.readTree(composedDocumentJson);
            String title = getText(root.path("title"), task.getTopic());

            try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                XWPFParagraph titleParagraph = document.createParagraph();
                titleParagraph.setAlignment(ParagraphAlignment.CENTER);
                XWPFRun titleRun = titleParagraph.createRun();
                titleRun.setBold(true);
                titleRun.setFontSize(18);
                titleRun.setText(title);

                XWPFParagraph blank = document.createParagraph();
                blank.createRun().setText("");

                JsonNode sections = root.path("sections");
                if (sections.isArray()) {
                    for (JsonNode section : sections) {
                        String sectionNo = getText(section.path("sectionNo"), "");
                        String sectionTitle = getText(section.path("sectionTitle"), "");
                        String content = getText(section.path("content"), "");

                        XWPFParagraph heading = document.createParagraph();
                        XWPFRun headingRun = heading.createRun();
                        headingRun.setBold(true);
                        headingRun.setFontSize(14);
                        headingRun.setText((sectionNo + " " + sectionTitle).trim());

                        // 正文按行写入，保留章节内容中的换行结构。
                        for (String line : content.split("\\r?\\n")) {
                            XWPFParagraph p = document.createParagraph();
                            XWPFRun run = p.createRun();
                            run.setFontSize(12);
                            run.setText(line);
                        }
                    }
                }

                document.write(output);
                return output.toByteArray();
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成 Word 失败: " + ex.getMessage());
        }
    }

    private String getText(JsonNode node, String fallback) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return fallback;
        }
        String text = node.asText();
        return StringUtils.hasText(text) ? text : fallback;
    }

    /**
     * 目录落库为章节骨架。
     * 作用：并行写作开始前，让每个章节先有一条可追踪记录（PENDING）。
     */
    private void upsertSectionSkeletonRows(String taskNo, List<StandardTocSection> tocSections) {
        if (CollectionUtils.isEmpty(tocSections)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (StandardTocSection item : tocSections) {
            if (item == null || !StringUtils.hasText(item.sectionNo())) {
                continue;
            }
            StandardAuthorSection row = standardAuthorSectionRepository.selectOne(
                new LambdaQueryWrapper<StandardAuthorSection>()
                    .eq(StandardAuthorSection::getTaskNo, taskNo)
                    .eq(StandardAuthorSection::getSectionNo, item.sectionNo())
                    .eq(StandardAuthorSection::getIsDeleted, 0)
                    .last("limit 1")
            );
            if (row == null) {
                row = new StandardAuthorSection();
                row.setTaskNo(taskNo);
                row.setSectionNo(item.sectionNo());
                row.setSectionTitle(item.sectionTitle());
                row.setAgentType(item.agentType());
                row.setStatus(StandardAuthorSectionStatus.PENDING.name());
                row.setSortNo(item.sortNo());
                row.setWordCount(0);
                row.setTokenInput(0);
                row.setTokenOutput(0);
                row.setRetryCount(0);
                row.setCreatedAt(now);
                row.setUpdatedAt(now);
                row.setIsDeleted(0);
                standardAuthorSectionRepository.insert(row);
                continue;
            }
            row.setSectionTitle(item.sectionTitle());
            row.setAgentType(item.agentType());
            row.setSortNo(item.sortNo());
            row.setUpdatedAt(now);
            standardAuthorSectionRepository.updateById(row);
        }
    }

    /**
     * 保存章节并行执行结果。
     * 包含三部分数据：
     * 1) 章节正文；
     * 2) 章节证据摘要 JSON；
     * 3) 引用明细表。
     */
    private void saveSectionResults(String taskNo, Map<String, StandardSectionExecutionResult> sectionResultMap) {
        if (sectionResultMap == null || sectionResultMap.isEmpty()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "章节生成结果为空");
        }

        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<String, StandardSectionExecutionResult> entry : sectionResultMap.entrySet()) {
            StandardSectionExecutionResult result = entry.getValue();
            if (result == null || !StringUtils.hasText(result.sectionNo())) {
                continue;
            }

            StandardAuthorSection row = standardAuthorSectionRepository.selectOne(
                new LambdaQueryWrapper<StandardAuthorSection>()
                    .eq(StandardAuthorSection::getTaskNo, taskNo)
                    .eq(StandardAuthorSection::getSectionNo, result.sectionNo())
                    .eq(StandardAuthorSection::getIsDeleted, 0)
                    .last("limit 1")
            );
            if (row == null) {
                row = new StandardAuthorSection();
                row.setTaskNo(taskNo);
                row.setSectionNo(result.sectionNo());
                row.setCreatedAt(now);
                row.setIsDeleted(0);
            }

            String content = safeText(result.contentMd(), "");
            row.setSectionTitle(result.sectionTitle());
            row.setAgentType(result.agentType());
            row.setStatus(StandardAuthorSectionStatus.SUCCESS.name());
            row.setContentMd(limitLongText(content));
            row.setWordCount(countWord(content));
            row.setTokenInput(0);
            row.setTokenOutput(0);
            row.setRetryCount(0);
            row.setSourceRefsJson(limitLongText(writeJsonQuietly(result.evidences())));
            row.setUpdatedAt(now);

            if (row.getId() == null) {
                standardAuthorSectionRepository.insert(row);
            } else {
                standardAuthorSectionRepository.updateById(row);
            }

            rebuildSectionReferences(taskNo, result.sectionNo(), result.evidences());
        }
    }

    /**
     * 重建章节引用明细：先删后插。
     * 这样能确保重复执行章节时，引用始终与最新正文一致。
     */
    private void rebuildSectionReferences(String taskNo, String sectionNo, List<AgentEvidence> evidences) {
        standardAuthorReferenceRepository.delete(
            new LambdaQueryWrapper<StandardAuthorReference>()
                .eq(StandardAuthorReference::getTaskNo, taskNo)
                .eq(StandardAuthorReference::getSectionNo, sectionNo)
        );

        if (CollectionUtils.isEmpty(evidences)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        for (AgentEvidence evidence : evidences) {
            if (evidence == null) {
                continue;
            }
            StandardAuthorReference ref = new StandardAuthorReference();
            ref.setTaskNo(taskNo);
            ref.setSectionNo(sectionNo);
            ref.setRefType("FILE");
            ref.setRefSource(evidence.fileName());
            ref.setRefId(evidence.fileId() == null ? null : String.valueOf(evidence.fileId()));
            ref.setRefName(evidence.fileName());
            ref.setRefUri(null);
            ref.setQuoteText(limitText(evidence.content(), 1000));
            ref.setScore(toBigDecimal(evidence.score()));
            ref.setPageNo(evidence.pageNo());
            ref.setChunkId(evidence.chunkId());
            ref.setCreatedAt(now);
            ref.setUpdatedAt(now);
            ref.setIsDeleted(0);
            standardAuthorReferenceRepository.insert(ref);
        }
    }

    private BigDecimal toBigDecimal(Double score) {
        if (score == null) {
            return null;
        }
        return BigDecimal.valueOf(score);
    }

    /**
     * 工作流状态写入统一入口。
     * 所有节点切换都通过该方法落库，避免状态更新分散导致口径不一致。
     */
    private void updateTaskStatus(StandardAuthorTask task,
                                  StandardAuthorTaskStatus status,
                                  String currentNode,
                                  int progress,
                                  LocalDateTime startedAt,
                                  LocalDateTime finishedAt) {
        task.setStatus(status.name());
        task.setCurrentNode(currentNode);
        task.setProgressPercent(progress);
        if (startedAt != null) {
            task.setStartedAt(startedAt);
        }
        if (finishedAt != null) {
            task.setFinishedAt(finishedAt);
        }
        task.setUpdatedAt(LocalDateTime.now());
        standardAuthorTaskRepository.updateById(task);
    }

    /**
     * 任务失败统一收口。
     * 若任务已被用户取消则不覆盖，避免状态被反向改写。
     */
    private void markTaskFailed(Long taskId, String reason) {
        StandardAuthorTask task = standardAuthorTaskRepository.selectById(taskId);
        if (task == null) {
            return;
        }
        if (StandardAuthorTaskStatus.CANCELED.name().equals(task.getStatus())) {
            return;
        }
        task.setStatus(StandardAuthorTaskStatus.FAILED.name());
        task.setCurrentNode("FAILED");
        task.setErrorMessage(limitText(reason, 1000));
        task.setFinishedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        standardAuthorTaskRepository.updateById(task);
    }

    /**
     * 事务后投递消息，保证“任务落库成功”与“消息投递”先后关系。
     */
    private void dispatchTaskMessageAfterCommit(StandardAuthorTaskMessage message) {
        Runnable action = () -> publishTaskMessage(message);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    /**
     * 标准编写任务消息投递。
     * 失败时会把任务打成 FAILED，避免任务长时间停留在 WAITING_DISPATCH。
     */
    private void publishTaskMessage(StandardAuthorTaskMessage message) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException ex) {
            markTaskFailed(message.taskId(), "任务消息序列化失败: " + ex.getMessage());
            return;
        }

        try {
            var result = kafkaTemplate.send(
                    standardAuthoringProperties.getQueue().getTopic(),
                    message.taskNo(),
                    payload
                )
                .get(KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (result != null && result.getRecordMetadata() != null) {
                log.info("【标准编写Kafka投递成功】taskNo={}, topic={}, partition={}, offset={}",
                    message.taskNo(),
                    result.getRecordMetadata().topic(),
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
            }
        } catch (TimeoutException ex) {
            markTaskFailed(message.taskId(), "任务消息投递超时");
        } catch (ExecutionException ex) {
            String cause = ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage();
            markTaskFailed(message.taskId(), "任务消息投递失败: " + cause);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            markTaskFailed(message.taskId(), "任务消息投递被中断");
        } catch (Exception ex) {
            markTaskFailed(message.taskId(), "任务消息投递异常: " + ex.getMessage());
        }
    }

    private StandardAuthorTaskMessage parseTaskMessage(String payload) {
        if (!StringUtils.hasText(payload)) {
            return null;
        }
        try {
            return objectMapper.readValue(payload, StandardAuthorTaskMessage.class);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "标准编写任务消息格式非法: " + ex.getMessage());
        }
    }

    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception ex) {
            if (isClientDisconnected(ex)) {
                throw new SseClientDisconnectedException(ex);
            }
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "SSE 事件推送失败: " + ex.getMessage());
        }
    }

    private void sendEventQuietly(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception ignore) {
            // SSE 通道可能已关闭，这里静默处理避免覆盖主异常。
        }
    }

    private String simplifyExceptionMessage(Throwable throwable) {
        if (throwable == null) {
            return "unknown";
        }
        Throwable cause = throwable.getCause();
        if (cause != null && StringUtils.hasText(cause.getMessage())) {
            return cause.getMessage();
        }
        return StringUtils.hasText(throwable.getMessage()) ? throwable.getMessage() : throwable.getClass().getSimpleName();
    }

    /**
     * 判断是否为 SSE 客户端断开导致的异常。
     * 这类异常通常出现在前端主动关闭页面、网络切换、代理超时等场景，应按“正常断链”处理。
     */
    private boolean isClientDisconnected(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor != null) {
            String className = cursor.getClass().getName();
            if (className.contains("ClientAbortException")) {
                return true;
            }

            String message = cursor.getMessage();
            if (StringUtils.hasText(message)) {
                String lower = message.toLowerCase(Locale.ROOT);
                if (lower.contains("broken pipe")
                    || lower.contains("connection reset")
                    || lower.contains("connection aborted")
                    || lower.contains("socket closed")
                    || lower.contains("stream is closed")) {
                    return true;
                }
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    /**
     * SSE 客户端断开专用异常，用于把“断链”与“系统错误”分流。
     */
    private static final class SseClientDisconnectedException extends RuntimeException {
        private SseClientDisconnectedException(Throwable cause) {
            super(cause);
        }
    }

    private StandardAuthorTask requireTask(Long userId, String taskNo) {
        StandardAuthorTask task = standardAuthorTaskRepository.selectOne(
            new LambdaQueryWrapper<StandardAuthorTask>()
                .eq(StandardAuthorTask::getTaskNo, taskNo)
                .eq(StandardAuthorTask::getUserId, userId)
                .eq(StandardAuthorTask::getIsDeleted, 0)
                .last("limit 1")
        );
        if (task == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "标准编写任务不存在或无权限访问");
        }
        return task;
    }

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

    private void ensureModuleEnabled() {
        if (!standardAuthoringProperties.isEnabled()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "标准编写模块已禁用");
        }
    }

    private String normalizeMode(String mode) {
        if (!StringUtils.hasText(mode)) {
            return "AUTO";
        }
        String safeMode = mode.trim().toUpperCase(Locale.ROOT);
        return "MANUAL".equals(safeMode) ? "MANUAL" : "AUTO";
    }

    private List<Long> normalizeFileIds(List<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return List.of();
        }
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        for (Long fileId : fileIds) {
            if (fileId != null && fileId > 0) {
                set.add(fileId);
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * 校验请求中的文件列表，要求：
     * 1) 文件属于当前用户；
     * 2) 文件已解析成功；
     * 3) 文件未逻辑删除。
     * 不满足时直接拒绝创建任务，避免后续异步阶段才暴露权限/数据问题。
     */
    private List<Long> validateAndNormalizeFileIds(Long userId, List<Long> requestedFileIds) {
        List<Long> normalized = normalizeFileIds(requestedFileIds);
        if (normalized.isEmpty()) {
            return normalized;
        }

        List<AgentFile> rows = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .in(AgentFile::getId, normalized)
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getParseStatus, FileParseStatus.SUCCESS.code())
                .eq(AgentFile::getIsDeleted, 0)
        );

        Set<Long> validIds = new HashSet<>();
        for (AgentFile row : rows) {
            if (row != null && row.getId() != null) {
                validIds.add(row.getId());
            }
        }

        List<Long> invalidIds = new ArrayList<>();
        for (Long fileId : normalized) {
            if (!validIds.contains(fileId)) {
                invalidIds.add(fileId);
            }
        }
        if (!invalidIds.isEmpty()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR,
                "存在无权限或未解析成功的文件，无法创建任务: " + invalidIds);
        }
        return normalized;
    }

    private List<Long> parseFileIds(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            List<Long> list = objectMapper.readValue(json, LONG_LIST_TYPE);
            return normalizeFileIds(list);
        } catch (Exception ex) {
            log.warn("解析任务 fileIdsJson 失败，默认空列表。json={}, reason={}", json, ex.getMessage());
            return List.of();
        }
    }

    private String writeJsonQuietly(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            log.warn("JSON 序列化失败，返回空。reason={}", ex.getMessage());
            return null;
        }
    }

    private String limitText(String text, int maxLen) {
        if (!StringUtils.hasText(text)) {
            return text;
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        return trimmed.substring(0, maxLen);
    }

    private String limitLongText(String text) {
        return limitText(text, 20000);
    }

    private int countWord(String text) {
        if (!StringUtils.hasText(text)) {
            return 0;
        }
        return text.replaceAll("\\s+", "").length();
    }

    private String safeText(String text, String fallback) {
        return StringUtils.hasText(text) ? text.trim() : fallback;
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private String buildTaskNo() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "STD_AUTH_" + suffix;
    }

    private String buildExportObjectKey(String taskNo, String fileName) {
        LocalDateTime now = LocalDateTime.now();
        String year = now.format(DateTimeFormatter.ofPattern("yyyy"));
        String month = now.format(DateTimeFormatter.ofPattern("MM"));
        String prefix = safeText(standardAuthoringProperties.getExport().getObjectPrefix(), "/standard/generated");
        return prefix + "/" + year + "/" + month + "/" + taskNo + "/" + fileName;
    }

    private String buildExportFileName(String topic) {
        String safeTopic = safeText(topic, "标准编写结果")
            .replaceAll("[\\\\/:*?\"<>|]", "_")
            .replaceAll("\\s+", " ")
            .trim();
        if (safeTopic.length() > 80) {
            safeTopic = safeTopic.substring(0, 80);
        }
        if (!StringUtils.hasText(safeTopic)) {
            safeTopic = "标准编写结果";
        }
        return safeTopic + ".docx";
    }

    private StandardAuthorTaskDetailVo toTaskDetailVo(StandardAuthorTask task) {
        return new StandardAuthorTaskDetailVo(
            task.getTaskNo(),
            task.getTopic(),
            task.getIndustry(),
            task.getStandardType(),
            task.getMode(),
            task.getStatus(),
            task.getCurrentNode(),
            task.getProgressPercent(),
            task.getErrorMessage(),
            task.getStartedAt(),
            task.getFinishedAt(),
            task.getCreatedAt(),
            task.getUpdatedAt()
        );
    }

    private StandardAuthorAgentTraceVo toAgentTraceVo(StandardAuthorAgentTrace trace) {
        return new StandardAuthorAgentTraceVo(
            trace.getId(),
            trace.getTaskNo(),
            trace.getAgentKey(),
            trace.getAgentName(),
            trace.getAgentType(),
            trace.getSectionNo(),
            trace.getSectionTitle(),
            trace.getStatus(),
            trace.getInputSummary(),
            trace.getOutputSummary(),
            trace.getThinkingJson(),
            trace.getErrorMessage(),
            trace.getStartedAt(),
            trace.getFinishedAt(),
            trace.getDurationMs(),
            trace.getUpdatedAt()
        );
    }

    private Map<String, Object> buildExportThinkingSnapshot(String objective, String strategy, String outcome) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("stage", "EXPORT");
        snapshot.put("objective", objective);
        snapshot.put("strategy", strategy);
        snapshot.put("outcome", outcome);
        snapshot.put("capturedAt", LocalDateTime.now());
        return snapshot;
    }

    private StandardAuthorExportVo toExportVo(StandardAuthorExport export) {
        return new StandardAuthorExportVo(
            export.getTaskNo(),
            export.getFileName(),
            export.getOssUrl(),
            export.getFileSize(),
            export.getStatus(),
            export.getErrorMessage(),
            export.getUpdatedAt()
        );
    }
}
