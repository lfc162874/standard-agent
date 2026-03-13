package com.easyai.standardagent.standardauthoring;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.easyai.standardagent.agent.query.AgentEvidence;
import com.easyai.standardagent.agent.query.AgentToolExecutor;
import com.easyai.standardagent.agent.query.AgentToolResult;
import com.easyai.standardagent.ai.ModelGateway;
import com.easyai.standardagent.domain.StandardAuthorAgentTrace;
import com.easyai.standardagent.domain.StandardAuthorRule;
import com.easyai.standardagent.domain.StandardAuthorTask;
import com.easyai.standardagent.repository.StandardAuthorRuleRepository;
import com.easyai.standardagent.standardauthoring.model.StandardSectionExecutionResult;
import com.easyai.standardagent.standardauthoring.model.StandardTocSection;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 标准编写 Graph 运行器。
 * 将“多 Agent + Graph 流程”落地为可执行的方法组，供服务层按状态机驱动。
 *
 * <p>设计说明：
 * 1) 该类按节点拆分多智能体能力，而不是把全部逻辑塞进一个大 Prompt。
 * 2) 每个节点都遵循“准备上下文 -> 执行 -> 结构化输出 -> 失败降级”范式。
 * 3) Service 层按节点顺序调用这些方法，形成可观测的工作流状态机。
 * 4) 章节写作节点通过并发执行实现多 Agent 并行编写。
 * 5) 该类只负责“节点执行语义”，不负责任务状态落库；状态流转由 Service 层统一管理。
 *
 * <p>节点职责边界：
 * - Plan/Toc：负责“结构和约束”。
 * - SectionParallel：负责“章节正文生产”。
 * - Review：负责“质量门禁与问题清单”。
 * - Compose：负责“整稿装配与导出输入数据”。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StandardAuthoringGraphRunner {

    private static final TypeReference<List<Map<String, Object>>> LIST_MAP_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<StandardTocSection>> TOC_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, StandardSectionExecutionResult>> SECTION_RESULT_MAP_TYPE = new TypeReference<>() {
    };

    private static final String NODE_PLAN = "plan_agent";
    private static final String NODE_TOC = "toc_agent";
    private static final String NODE_SECTION = "section_parallel_agent";
    private static final String NODE_REVIEW = "review_agent";
    private static final String NODE_COMPOSE = "compose_agent";

    private static final String STATE_PLANNING_BRIEF = "planningBrief";
    private static final String STATE_TOC_JSON = "tocJson";
    private static final String STATE_SECTION_RESULT_JSON = "sectionResultJson";
    private static final String STATE_REVIEW_REPORT = "reviewReport";
    private static final String STATE_COMPOSED_DOCUMENT = "composedDocument";

    private final ModelGateway modelGateway;
    private final AgentToolExecutor agentToolExecutor;
    private final StandardAuthorRuleRepository standardAuthorRuleRepository;
    private final StandardAuthoringProperties standardAuthoringProperties;
    private final StandardAuthoringTraceRecorder traceRecorder;
    private final ObjectMapper objectMapper;

    /**
     * 统一执行“标准编写多智能体工作流”。
     * 该方法直接使用 Spring AI Alibaba Graph 的 StateGraph/CompiledGraph，
     * 由 Graph 负责节点编排顺序，业务层只关心输入任务和最终结果。
     *
     * <p>节点顺序：
     * Plan -> Toc -> SectionParallel -> Review -> Compose
     */
    public StandardAuthoringWorkflowResult runAuthoringWorkflow(StandardAuthorTask task, List<Long> requestedFileIds) {
        List<Long> safeRequestedFileIds = requestedFileIds == null ? List.of() : new ArrayList<>(requestedFileIds);
        CompiledGraph compiledGraph = buildCompiledGraph(task, safeRequestedFileIds);

        // Graph 入口参数不承载业务字段，仅用于触发执行；业务数据由节点闭包和状态键维护。
        OverAllState finalState = compiledGraph.invoke(Map.of("taskNo", safeText(task.getTaskNo(), "UNKNOWN_TASK")))
            .orElseThrow(() -> new IllegalStateException("标准编写 Graph 未返回最终状态"));

        String planningBrief = readStateString(finalState, STATE_PLANNING_BRIEF, "");
        List<StandardTocSection> tocSections = parseTocSectionsJson(readStateString(finalState, STATE_TOC_JSON, "[]"));
        Map<String, StandardSectionExecutionResult> sectionResultMap =
            parseSectionResultMapJson(readStateString(finalState, STATE_SECTION_RESULT_JSON, "{}"));
        String reviewReport = readStateString(finalState, STATE_REVIEW_REPORT, "{}");
        String composedDocumentJson = readStateString(finalState, STATE_COMPOSED_DOCUMENT, "{}");

        return new StandardAuthoringWorkflowResult(
            planningBrief,
            tocSections,
            sectionResultMap,
            reviewReport,
            composedDocumentJson
        );
    }

    /**
     * 构建并编译标准编写 Graph。
     * 这里将原来的“手动串行调用”改为“Graph 节点编排”，确保真正走 Spring AI Alibaba Graph。
     */
    private CompiledGraph buildCompiledGraph(StandardAuthorTask task, List<Long> requestedFileIds) {
        try {
            StateGraph graph = new StateGraph();

            // 节点1：规划。
            graph.addNode(NODE_PLAN, AsyncNodeAction.node_async(state -> {
                StandardAuthorAgentTrace trace = traceRecorder.start(
                    task.getTaskNo(),
                    NODE_PLAN,
                    "PlanAgent",
                    "GRAPH_NODE",
                    null,
                    null,
                    "topic=" + safeText(task.getTopic(), "-")
                        + ", industry=" + safeText(task.getIndustry(), "-")
                        + ", standardType=" + safeText(task.getStandardType(), "-"),
                    buildThinkingSnapshot(
                        "PLAN",
                        "生成标准编写总体规划摘要",
                        "topic=" + safeText(task.getTopic(), "-") + ", industry=" + safeText(task.getIndustry(), "-"),
                        "读取 PLAN/COMMON 规则并生成可执行边界",
                        "先给出编写边界，再约束章节结构",
                        null
                    )
                );
                try {
                    String planningBrief = runPlanAgent(task);
                    traceRecorder.success(
                        trace,
                        "规划摘要长度=" + safeText(planningBrief, "").length(),
                        buildThinkingSnapshot(
                            "PLAN",
                            "完成总体规划",
                            "摘要长度=" + safeText(planningBrief, "").length(),
                            "结构化文本输出",
                            "可进入目录生成",
                            previewText(planningBrief, 200)
                        )
                    );
                    return Map.of(STATE_PLANNING_BRIEF, safeText(planningBrief, ""));
                } catch (Exception ex) {
                    traceRecorder.fail(
                        trace,
                        ex.getMessage(),
                        buildThinkingSnapshot("PLAN", "规划失败", null, null, "进入失败分支", ex.getMessage())
                    );
                    throw ex;
                }
            }));

            // 节点2：目录。
            graph.addNode(NODE_TOC, AsyncNodeAction.node_async(state -> {
                String planningBrief = readStateString(state, STATE_PLANNING_BRIEF, "");
                StandardAuthorAgentTrace trace = traceRecorder.start(
                    task.getTaskNo(),
                    NODE_TOC,
                    "TocAgent",
                    "GRAPH_NODE",
                    null,
                    null,
                    "planningBriefLength=" + planningBrief.length(),
                    buildThinkingSnapshot(
                        "TOC",
                        "生成标准目录",
                        "planningBriefLength=" + planningBrief.length(),
                        "按 GB/T 1.1-2020 结构输出 JSON 目录",
                        "确保章节完整且可并行执行",
                        null
                    )
                );
                try {
                    List<StandardTocSection> tocSections = runTocAgent(task, planningBrief);
                    traceRecorder.success(
                        trace,
                        "目录章节数=" + tocSections.size(),
                        buildThinkingSnapshot(
                            "TOC",
                            "目录生成成功",
                            "tocCount=" + tocSections.size(),
                            "校验 sectionNo/sortNo/agentType",
                            "进入章节并行生成",
                            writeJsonOrDefault(tocSections, "[]")
                        )
                    );
                    return Map.of(STATE_TOC_JSON, writeJsonOrDefault(tocSections, "[]"));
                } catch (Exception ex) {
                    traceRecorder.fail(
                        trace,
                        ex.getMessage(),
                        buildThinkingSnapshot("TOC", "目录生成失败", null, null, "进入失败分支", ex.getMessage())
                    );
                    throw ex;
                }
            }));

            // 节点3：并行章节写作。
            graph.addNode(NODE_SECTION, AsyncNodeAction.node_async(state -> {
                String planningBrief = readStateString(state, STATE_PLANNING_BRIEF, "");
                List<StandardTocSection> tocSections = parseTocSectionsJson(readStateString(state, STATE_TOC_JSON, "[]"));
                StandardAuthorAgentTrace trace = traceRecorder.start(
                    task.getTaskNo(),
                    NODE_SECTION,
                    "SectionParallelAgent",
                    "GRAPH_NODE",
                    null,
                    null,
                    "tocCount=" + tocSections.size() + ", requestedFileCount=" + requestedFileIds.size(),
                    buildThinkingSnapshot(
                        "SECTION_PARALLEL",
                        "并行执行所有章节智能体",
                        "tocCount=" + tocSections.size() + ", fileCount=" + requestedFileIds.size(),
                        "按章节独立检索证据并生成正文",
                        "汇总 sectionNo -> content 结果",
                        null
                    )
                );
                try {
                    Map<String, StandardSectionExecutionResult> sectionResultMap = runSectionParallelAgents(
                        task,
                        tocSections,
                        planningBrief,
                        requestedFileIds
                    );
                    traceRecorder.success(
                        trace,
                        "已完成章节数=" + sectionResultMap.size(),
                        buildThinkingSnapshot(
                            "SECTION_PARALLEL",
                            "章节并行生成完成",
                            "sectionResultCount=" + sectionResultMap.size(),
                            "Join 所有并行 Future",
                            "进入校对阶段",
                            null
                        )
                    );
                    return Map.of(STATE_SECTION_RESULT_JSON, writeJsonOrDefault(sectionResultMap, "{}"));
                } catch (Exception ex) {
                    traceRecorder.fail(
                        trace,
                        ex.getMessage(),
                        buildThinkingSnapshot("SECTION_PARALLEL", "章节并行失败", null, null, "进入失败分支", ex.getMessage())
                    );
                    throw ex;
                }
            }));

            // 节点4：校对。
            graph.addNode(NODE_REVIEW, AsyncNodeAction.node_async(state -> {
                List<StandardTocSection> tocSections = parseTocSectionsJson(readStateString(state, STATE_TOC_JSON, "[]"));
                Map<String, StandardSectionExecutionResult> sectionResultMap =
                    parseSectionResultMapJson(readStateString(state, STATE_SECTION_RESULT_JSON, "{}"));
                StandardAuthorAgentTrace trace = traceRecorder.start(
                    task.getTaskNo(),
                    NODE_REVIEW,
                    "ReviewAgent",
                    "GRAPH_NODE",
                    null,
                    null,
                    "tocCount=" + tocSections.size() + ", sectionResultCount=" + sectionResultMap.size(),
                    buildThinkingSnapshot(
                        "REVIEW",
                        "进行章节质量校对",
                        "tocCount=" + tocSections.size() + ", sectionResultCount=" + sectionResultMap.size(),
                        "检查内容缺失和术语结构等规则",
                        "输出结构化 review report",
                        null
                    )
                );
                try {
                    String reviewReport = runReviewAgent(task, tocSections, sectionResultMap);
                    traceRecorder.success(
                        trace,
                        "校对报告长度=" + safeText(reviewReport, "").length(),
                        buildThinkingSnapshot(
                            "REVIEW",
                            "校对完成",
                            "reportLength=" + safeText(reviewReport, "").length(),
                            "聚合 issues/suggestions",
                            "进入编排阶段",
                            previewText(reviewReport, 300)
                        )
                    );
                    return Map.of(STATE_REVIEW_REPORT, safeText(reviewReport, "{}"));
                } catch (Exception ex) {
                    traceRecorder.fail(
                        trace,
                        ex.getMessage(),
                        buildThinkingSnapshot("REVIEW", "校对失败", null, null, "进入失败分支", ex.getMessage())
                    );
                    throw ex;
                }
            }));

            // 节点5：编排成稿。
            graph.addNode(NODE_COMPOSE, AsyncNodeAction.node_async(state -> {
                List<StandardTocSection> tocSections = parseTocSectionsJson(readStateString(state, STATE_TOC_JSON, "[]"));
                Map<String, StandardSectionExecutionResult> sectionResultMap =
                    parseSectionResultMapJson(readStateString(state, STATE_SECTION_RESULT_JSON, "{}"));
                String reviewReport = readStateString(state, STATE_REVIEW_REPORT, "{}");
                StandardAuthorAgentTrace trace = traceRecorder.start(
                    task.getTaskNo(),
                    NODE_COMPOSE,
                    "ComposeAgent",
                    "GRAPH_NODE",
                    null,
                    null,
                    "reviewReportLength=" + reviewReport.length(),
                    buildThinkingSnapshot(
                        "COMPOSE",
                        "编排整稿文档结构",
                        "reviewReportLength=" + reviewReport.length(),
                        "按目录顺序聚合各章节内容",
                        "输出可导出的 composedDocument",
                        null
                    )
                );
                try {
                    String composedDocument = runComposeAgent(task, tocSections, sectionResultMap, reviewReport);
                    traceRecorder.success(
                        trace,
                        "编排文稿长度=" + safeText(composedDocument, "").length(),
                        buildThinkingSnapshot(
                            "COMPOSE",
                            "编排完成",
                            "documentLength=" + safeText(composedDocument, "").length(),
                            "构建 title/review/sections 结构",
                            "可进入导出",
                            previewText(composedDocument, 300)
                        )
                    );
                    return Map.of(STATE_COMPOSED_DOCUMENT, safeText(composedDocument, "{}"));
                } catch (Exception ex) {
                    traceRecorder.fail(
                        trace,
                        ex.getMessage(),
                        buildThinkingSnapshot("COMPOSE", "编排失败", null, null, "进入失败分支", ex.getMessage())
                    );
                    throw ex;
                }
            }));

            // Graph 连线：START -> Plan -> Toc -> Section -> Review -> Compose -> END
            graph.addEdge(StateGraph.START, NODE_PLAN);
            graph.addEdge(NODE_PLAN, NODE_TOC);
            graph.addEdge(NODE_TOC, NODE_SECTION);
            graph.addEdge(NODE_SECTION, NODE_REVIEW);
            graph.addEdge(NODE_REVIEW, NODE_COMPOSE);
            graph.addEdge(NODE_COMPOSE, StateGraph.END);

            return graph.compile();
        } catch (GraphStateException ex) {
            throw new IllegalStateException("构建标准编写 Graph 失败", ex);
        }
    }

    /**
     * 标准编写 Graph 统一输出结果。
     */
    public record StandardAuthoringWorkflowResult(
        String planningBrief,
        List<StandardTocSection> tocSections,
        Map<String, StandardSectionExecutionResult> sectionResultMap,
        String reviewReport,
        String composedDocumentJson
    ) {
    }

    /**
     * PlanAgent：任务规划。
     * 输入：任务主题、行业、标准类型。
     * 输出：用于后续目录和章节写作的统一“规划摘要”。
     *
     * <p>执行步骤：
     * 1) 读取 PLAN/COMMON 规则，作为规划约束。
     * 2) 组装规划 Prompt，强调“边界、对象、章节约束”。
     * 3) 调模型生成规划摘要。
     * 4) 若模型失败则回退默认规划文本，确保链路不中断。
     */
    public String runPlanAgent(StandardAuthorTask task) {
        // 规划节点使用 PLAN + COMMON 规则，确保整体写作边界先被约束。
        String ruleContext = buildRuleContext("PLAN", "COMMON");
        String prompt = """
            你是标准编写任务规划Agent。
            请基于以下输入生成“任务规划摘要”，用于后续章节写作。

            【标准主题】%s
            【行业】%s
            【标准类型】%s
            【规则约束】
            %s

            输出要求：
            1. 用中文输出。
            2. 包含适用范围、目标对象、编写边界、章节约束。
            3. 输出纯文本，不要Markdown代码块。
            """.formatted(
            safeText(task.getTopic(), "-"),
            safeText(task.getIndustry(), "-"),
            safeText(task.getStandardType(), "-"),
            ruleContext
        );
        // 若模型不可用，回退到最小可用规划摘要，保证后续节点仍可执行。
        String fallback = "规划摘要：本标准面向" + safeText(task.getIndustry(), "目标行业")
            + "，主题为“" + safeText(task.getTopic(), "标准编写") + "”，应按 GB/T 1.1-2020 完成目录、术语、技术要求、试验方法和检验规则等章节编写。";
        return generateWithFallback("PlanAgent", prompt, task.getModelName(), fallback);
    }

    /**
     * TocAgent：目录生成。
     * 优先解析模型返回的 JSON，失败时回退到默认目录。
     * 输入：PlanAgent 输出的规划摘要。
     * 输出：结构化目录项（sectionNo/sectionTitle/sortNo/agentType）。
     *
     * <p>执行步骤：
     * 1) 读取 TOC/COMMON 规则，限制目录结构。
     * 2) 调模型输出 JSON 数组目录。
     * 3) 解析 JSON 并做字段兜底（sortNo/agentType）。
     * 4) 解析失败则使用默认目录模板。
     */
    public List<StandardTocSection> runTocAgent(StandardAuthorTask task, String planningBrief) {
        // 目录节点约束目录结构，避免模型输出章节缺失或顺序混乱。
        String ruleContext = buildRuleContext("TOC", "COMMON");
        String prompt = """
            你是目次目录Agent。
            请根据规划摘要生成标准目录，严格遵循 GB/T 1.1-2020。

            【规划摘要】
            %s

            【规则约束】
            %s

            输出要求：
            1. 必须输出 JSON 数组。
            2. 数组项字段：sectionNo, sectionTitle, sortNo, agentType。
            3. sectionNo 使用 1,2,3... 或 A。
            4. agentType 可选值：SCOPE,NORMATIVE_REFERENCES,TERMS,TECHNICAL_REQUIREMENTS,TEST_METHOD,INSPECTION_RULE,MARK_PACKAGE_STORAGE,APPENDIX。
            5. 不允许输出 JSON 以外的文字。
            """.formatted(safeText(planningBrief, "-"), ruleContext);

        // 目录生成失败时回退默认目录，保障“可持续执行”而不是整体失败。
        String modelOutput = generateWithFallback("TocAgent", prompt, task.getModelName(), "[]");
        List<StandardTocSection> parsed = parseTocSections(modelOutput);
        if (!parsed.isEmpty()) {
            return parsed;
        }
        return defaultTocSections();
    }

    /**
     * SectionParallelAgent：并行生成章节。
     * 输入：目录、规划摘要、文件范围。
     * 输出：按章节号聚合的章节生成结果。
     *
     * <p>执行步骤：
     * 1) 准备目录与文件范围（自动或手动）。
     * 2) 按章节并发执行章节 Agent。
     * 3) 等待所有 Future 完成并做 Join 聚合。
     * 4) 返回 sectionNo -> 章节结果 映射，供后续 Review/Compose 使用。
     */
    public Map<String, StandardSectionExecutionResult> runSectionParallelAgents(StandardAuthorTask task,
                                                                                 List<StandardTocSection> tocSections,
                                                                                 String planningBrief,
                                                                                 List<Long> requestedFileIds) {
        // 目录缺失时使用标准默认目录，保证并行节点有稳定输入。
        List<StandardTocSection> safeToc = CollectionUtils.isEmpty(tocSections) ? defaultTocSections() : tocSections;
        // 统一收敛可访问文件：兼容“用户手选 fileIds”和“系统自动筛选”两种入口。
        List<Long> fileIds = resolveAvailableFileIds(task.getUserId(), requestedFileIds);
        // 并发度受配置控制，防止线程过多压垮模型/检索后端。
        int poolSize = Math.max(1, standardAuthoringProperties.getMaxSectionParallelism());
        ExecutorService executor = Executors.newFixedThreadPool(poolSize);

        try {
            List<CompletableFuture<StandardSectionExecutionResult>> futures = new ArrayList<>();
            for (StandardTocSection section : safeToc) {
                // 每个章节独立调用“章节 Agent”，互不阻塞。
                futures.add(CompletableFuture.supplyAsync(() -> generateSectionByAgent(task, section, planningBrief, fileIds), executor));
            }

            // 等待全部章节完成，形成并行 Join 点。
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            Map<String, StandardSectionExecutionResult> result = new LinkedHashMap<>();
            for (CompletableFuture<StandardSectionExecutionResult> future : futures) {
                StandardSectionExecutionResult item = future.join();
                if (item != null && StringUtils.hasText(item.sectionNo())) {
                    // 以 sectionNo 作为稳定键，便于后续节点按章节精确访问。
                    result.put(item.sectionNo(), item);
                }
            }
            return result;
        } finally {
            executor.shutdown();
            try {
                // 有界等待线程池退出，避免后台线程泄漏。
                if (!executor.awaitTermination(Math.max(5, standardAuthoringProperties.getSectionTimeoutSeconds()), TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                executor.shutdownNow();
            }
        }
    }

    /**
     * ReviewAgent：校对报告生成。
     * 输入：目录 + 各章节写作结果。
     * 输出：结构化校对报告 JSON。
     *
     * <p>本阶段定位：
     * - 不是重写章节，而是做“质量检查”和“问题报告”。
     * - 输出报告由后续编排节点一起入稿，供人工审核或后续自动修复使用。
     */
    public String runReviewAgent(StandardAuthorTask task,
                                 List<StandardTocSection> tocSections,
                                 Map<String, StandardSectionExecutionResult> sectionResultMap) {
        List<Map<String, Object>> issues = new ArrayList<>();
        for (StandardTocSection section : tocSections) {
            StandardSectionExecutionResult result = sectionResultMap.get(section.sectionNo());
            // 校验1：章节内容是否存在。
            if (result == null || !StringUtils.hasText(result.contentMd())) {
                issues.add(Map.of(
                    "level", "HIGH",
                    "sectionNo", section.sectionNo(),
                    "message", "章节内容缺失"
                ));
                continue;
            }
            // 校验2：术语章节是否具备基本结构（术语/英文/定义）。
            if (Objects.equals(section.sectionNo(), "3") && !hasTermTripletStructure(result.contentMd())) {
                issues.add(Map.of(
                    "level", "MEDIUM",
                    "sectionNo", "3",
                    "message", "术语章节疑似不满足“术语+英文+定义”三段式"
                ));
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("reviewTime", LocalDateTime.now());
        report.put("passed", issues.isEmpty());
        report.put("issueCount", issues.size());
        report.put("issues", issues);
        // Review 建议用于上层节点判断“直接导出”还是“提示人工复核”。
        report.put("suggestions", issues.isEmpty() ? List.of("结构完整，建议进入编排与导出") : List.of("请优先修复缺失章节与术语格式问题"));
        try {
            return objectMapper.writeValueAsString(report);
        } catch (JsonProcessingException ex) {
            return "{\"passed\":false,\"issueCount\":1,\"issues\":[{\"level\":\"HIGH\",\"message\":\"校对报告序列化失败\"}]}";
        }
    }

    /**
     * ComposeAgent：文稿编排。
     * 输入：目录、章节正文、校对报告。
     * 输出：整稿 JSON（后续可直接导出 Word）。
     *
     * <p>这里的“编排”是逻辑编排，不是复杂排版：
     * 1) 组装统一文档结构（title/industry/type/sections/review）。
     * 2) 固化排序和字段格式，保证导出层读取稳定。
     */
    public String runComposeAgent(StandardAuthorTask task,
                                  List<StandardTocSection> tocSections,
                                  Map<String, StandardSectionExecutionResult> sectionResultMap,
                                  String reviewReportJson) {
        List<Map<String, Object>> sections = new ArrayList<>();
        tocSections.stream()
            // 按 sortNo 排序，确保最终文稿和目录顺序一致。
            .sorted(Comparator.comparing(StandardTocSection::sortNo, Comparator.nullsLast(Integer::compareTo)))
            .forEach(section -> {
                StandardSectionExecutionResult result = sectionResultMap.get(section.sectionNo());
                String content = result == null ? "" : safeText(result.contentMd(), "");
                sections.add(Map.of(
                    "sectionNo", section.sectionNo(),
                    "sectionTitle", section.sectionTitle(),
                    "content", content
                ));
            });

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("title", safeText(task.getTopic(), "标准草案"));
        document.put("industry", task.getIndustry());
        document.put("standardType", task.getStandardType());
        document.put("generatedAt", LocalDateTime.now());
        document.put("reviewReport", parseJsonOrRaw(reviewReportJson));
        document.put("sections", sections);
        try {
            return objectMapper.writeValueAsString(document);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("ComposeAgent 结果序列化失败", ex);
        }
    }

    /**
     * 根据目录项选择具体章节 Agent 执行。
     * 输入：单个章节任务（章节号/标题/类型）、规划摘要、可用文件范围。
     * 输出：章节正文 + 对应证据列表。
     *
     * <p>该方法是“章节专家 Agent”统一执行模板：
     * 1) 先检索证据，再写作正文（证据优先，降低幻觉）。
     * 2) 把章节规则注入 Prompt，约束表达风格和结构。
     * 3) 保留章节回退模板，保障章节最小可用输出。
     */
    private StandardSectionExecutionResult generateSectionByAgent(StandardAuthorTask task,
                                                                  StandardTocSection section,
                                                                  String planningBrief,
                                                                  List<Long> fileIds) {
        String sectionNo = safeText(section.sectionNo(), "-");
        String sectionTitle = safeText(section.sectionTitle(), "未命名章节");
        String agentType = safeText(section.agentType(), "UNKNOWN");
        StandardAuthorAgentTrace trace = traceRecorder.start(
            task.getTaskNo(),
            "section_agent_" + sectionNo,
            agentType + "Agent",
            "SECTION_AGENT",
            sectionNo,
            sectionTitle,
            "planningBriefLength=" + safeText(planningBrief, "").length() + ", fileCount=" + fileIds.size(),
            buildThinkingSnapshot(
                "SECTION_AGENT",
                "生成章节正文",
                "sectionNo=" + sectionNo + ", sectionTitle=" + sectionTitle + ", fileCount=" + fileIds.size(),
                "先检索证据，再按章节规则生成内容",
                "输出章节正文与证据引用",
                null
            )
        );

        try {
            // 查询词拼接策略：主题 + 行业 + 章节信息，增强证据召回相关性。
            String query = buildSectionQuery(task, sectionNo, sectionTitle);
            // 章节先取证据再写作，避免纯幻觉生成。
            AgentToolResult<List<AgentEvidence>> evidenceResult = agentToolExecutor.fileVectorRetrieve(
                query,
                fileIds,
                Math.max(1, standardAuthoringProperties.getDefaultTopK())
            );
            List<AgentEvidence> evidences = evidenceResult == null || evidenceResult.data() == null
                ? List.of()
                : evidenceResult.data();
            // 将结构化证据压缩成可读上下文文本，控制注入规模。
            String evidenceContext = buildEvidenceContext(evidences);
            // 将章节映射到对应规则，确保章节输出符合该章节的编写规范。
            String ruleContext = buildRuleContext(sectionToRuleKey(sectionNo), "COMMON");

            String prompt = """
                你是标准编写专家Agent，负责章节：%s %s。
                请基于规划摘要、规则约束和证据内容生成章节正文。

                【标准主题】%s
                【规划摘要】%s
                【章节】%s %s
                【规则约束】%s
                【证据】%s

                要求：
                1. 输出中文规范文本。
                2. 保留章节编号和标题。
                3. 内容客观、可执行，不要输出代码块。
                """.formatted(
                sectionNo,
                sectionTitle,
                safeText(task.getTopic(), "-"),
                safeText(planningBrief, "-"),
                sectionNo,
                sectionTitle,
                ruleContext,
                evidenceContext
            );
            // 模型异常时回退到章节模板内容，保证整篇文稿可继续编排。
            String fallback = buildSectionFallback(sectionNo, sectionTitle, task);
            String content = generateWithFallback(agentType + "Agent", prompt, task.getModelName(), fallback);
            // 统一返回章节执行结果，后续节点只依赖该结构，不关心内部实现细节。
            StandardSectionExecutionResult result = new StandardSectionExecutionResult(sectionNo, sectionTitle, agentType, content, evidences);
            traceRecorder.success(
                trace,
                "章节生成成功，wordCount=" + countWord(content) + ", evidenceCount=" + evidences.size(),
                buildThinkingSnapshot(
                    "SECTION_AGENT",
                    "章节生成完成",
                    "query=" + query + ", evidenceCount=" + evidences.size(),
                    "结合规则与证据进行结构化写作",
                    "章节输出可用于 Review/Compose",
                    previewText(content, 300)
                )
            );
            return result;
        } catch (Exception ex) {
            traceRecorder.fail(
                trace,
                ex.getMessage(),
                buildThinkingSnapshot(
                    "SECTION_AGENT",
                    "章节生成失败",
                    "sectionNo=" + sectionNo + ", sectionTitle=" + sectionTitle,
                    null,
                    "进入失败分支",
                    ex.getMessage()
                )
            );
            throw ex;
        }
    }

    /**
     * 收敛当前任务可访问的文件集合。
     * 统一复用 AgentToolExecutor 的文件可用性/权限过滤策略，避免各节点重复实现。
     *
     * <p>注意：此处不直接查库，而是复用 Tool 层，保证文件权限与可用性规则只有一处实现。
     */
    private List<Long> resolveAvailableFileIds(Long userId, List<Long> requestedFileIds) {
        AgentToolResult<List<Long>> result = agentToolExecutor.fileSearch(userId, requestedFileIds);
        if (result == null || result.data() == null) {
            return List.of();
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        for (Long fileId : result.data()) {
            if (fileId != null && fileId > 0) {
                unique.add(fileId);
            }
        }
        return new ArrayList<>(unique);
    }

    /**
     * 构造章节检索查询词。
     * 该查询词会直接影响向量召回质量，因此固定由任务主题+行业+章节信息拼接生成。
     */
    private String buildSectionQuery(StandardAuthorTask task, String sectionNo, String sectionTitle) {
        return task.getTopic() + " " + task.getIndustry() + " " + sectionNo + " " + sectionTitle;
    }

    /**
     * 章节号映射规则键。
     * 目的是把目录章节路由到正确的规则集合（例如 4 -> TECHNICAL_REQUIREMENTS）。
     */
    private String sectionToRuleKey(String sectionNo) {
        if (!StringUtils.hasText(sectionNo)) {
            return "COMMON";
        }
        return switch (sectionNo.trim().toUpperCase(Locale.ROOT)) {
            case "1" -> "SCOPE";
            case "2" -> "NORMATIVE_REFERENCES";
            case "3" -> "TERMS";
            case "4" -> "TECHNICAL_REQUIREMENTS";
            case "5" -> "TEST_METHOD";
            case "6" -> "INSPECTION_RULE";
            case "7" -> "MARK_PACKAGE_STORAGE";
            default -> "APPENDIX";
        };
    }

    /**
     * 组装规则上下文文本。
     * 过滤策略：
     * 1) 仅启用且未删除；
     * 2) 命中 sectionKey 或 COMMON；
     * 3) 最多 8 条，避免 Prompt 过长。
     *
     * <p>返回文本直接用于 Prompt 注入，因此这里做了顺序与数量控制，保证模型输入稳定。
     */
    private String buildRuleContext(String... sectionKeys) {
        LinkedHashSet<String> keySet = new LinkedHashSet<>();
        if (sectionKeys != null) {
            for (String key : sectionKeys) {
                if (StringUtils.hasText(key)) {
                    keySet.add(key.trim().toUpperCase(Locale.ROOT));
                }
            }
        }

        List<StandardAuthorRule> rules = standardAuthorRuleRepository.selectList(null);
        if (CollectionUtils.isEmpty(rules)) {
            return "无内置规则，默认遵循 GB/T 1.1-2020 通用结构规则。";
        }

        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (StandardAuthorRule rule : rules) {
            if (rule == null || rule.getStatus() == null || rule.getStatus() != 1 || rule.getIsDeleted() != null && rule.getIsDeleted() == 1) {
                continue;
            }
            String key = rule.getSectionKey() == null ? "" : rule.getSectionKey().trim().toUpperCase(Locale.ROOT);
            if (!keySet.isEmpty() && !keySet.contains(key) && !"COMMON".equals(key)) {
                continue;
            }
            count++;
            // 按“序号 + 名称 + 内容”拼接，兼顾可读性与模型可解析性。
            builder.append(count)
                .append(". ")
                .append(safeText(rule.getRuleName(), "未命名规则"))
                .append("：")
                .append(safeText(rule.getRuleContent(), ""))
                .append('\n');
            if (count >= 8) {
                break;
            }
        }

        String text = builder.toString().trim();
        return StringUtils.hasText(text)
            ? text
            : "无匹配规则，默认遵循 GB/T 1.1-2020 通用结构规则。";
    }

    /**
     * 把证据列表转为 Prompt 文本。
     * 只保留文件名、页码、内容片段三类关键信息，限制最多 6 条。
     *
     * <p>为什么限制条数：章节写作是并行执行，若每章都注入过多证据会显著增大延迟与成本。
     */
    private String buildEvidenceContext(List<AgentEvidence> evidences) {
        if (CollectionUtils.isEmpty(evidences)) {
            return "未检索到可用行业证据。";
        }
        StringBuilder builder = new StringBuilder();
        int idx = 0;
        for (AgentEvidence evidence : evidences) {
            if (evidence == null || !StringUtils.hasText(evidence.content())) {
                continue;
            }
            idx++;
            // 使用“证据N”编号，便于模型在生成内容时引用具体证据片段。
            builder.append("【证据").append(idx).append("】")
                .append("文件=").append(safeText(evidence.fileName(), "-"))
                .append("，页码=").append(evidence.pageNo() == null ? "-" : evidence.pageNo())
                .append("，内容=").append(safeText(evidence.content(), ""))
                .append('\n');
            if (idx >= 6) {
                break;
            }
        }
        String text = builder.toString().trim();
        return StringUtils.hasText(text) ? text : "未检索到可用行业证据。";
    }

    /**
     * 章节兜底模板。
     * 在模型失败时返回最小可用章节文本，保证后续 Review/Compose/Export 不被中断。
     */
    private String buildSectionFallback(String sectionNo, String sectionTitle, StandardAuthorTask task) {
        return sectionNo + " " + sectionTitle + "\n\n"
            + "本章面向" + safeText(task.getIndustry(), "相关行业")
            + "，围绕“" + safeText(task.getTopic(), "标准主题")
            + "”提出规范性要求。具体内容应结合组织实际、现行标准和监管要求执行。";
    }

    /**
     * 术语章节快速校验。
     * 仅作为轻量校验，不替代完整标准审查。
     */
    private boolean hasTermTripletStructure(String content) {
        if (!StringUtils.hasText(content)) {
            return false;
        }
        String text = content.trim();
        return text.contains("定义") && text.matches("(?s).*[a-zA-Z]{3,}.*");
    }

    /**
     * 解析 TocAgent 输出的 JSON 数组。
     * 容错点：支持模型输出前后包含解释性文本，先抽取最外层数组再解析。
     *
     * <p>字段兜底策略：
     * - sortNo 缺失：按出现顺序自动补齐。
     * - agentType 缺失：通过章节号推断。
     */
    private List<StandardTocSection> parseTocSections(String modelOutput) {
        if (!StringUtils.hasText(modelOutput)) {
            return List.of();
        }
        String json = extractJsonArray(modelOutput);
        if (!StringUtils.hasText(json)) {
            return List.of();
        }

        try {
            List<Map<String, Object>> rows = objectMapper.readValue(json, LIST_MAP_TYPE);
            if (CollectionUtils.isEmpty(rows)) {
                return List.of();
            }
            List<StandardTocSection> sections = new ArrayList<>();
            int fallbackSortNo = 0;
            for (Map<String, Object> row : rows) {
                if (row == null) {
                    continue;
                }
                String sectionNo = safeText(toText(row.get("sectionNo")), null);
                String title = safeText(toText(row.get("sectionTitle")), null);
                String agentType = safeText(toText(row.get("agentType")), null);
                Integer sortNo = toInteger(row.get("sortNo"));
                fallbackSortNo++;
                if (!StringUtils.hasText(sectionNo) || !StringUtils.hasText(title)) {
                    continue;
                }
                if (sortNo == null || sortNo < 1) {
                    // 若模型未给出排序，使用解析顺序作为排序号。
                    sortNo = fallbackSortNo;
                }
                if (!StringUtils.hasText(agentType)) {
                    // agentType 缺失时回退章节号推断，防止并行节点无法路由。
                    agentType = inferAgentTypeBySectionNo(sectionNo);
                }
                sections.add(new StandardTocSection(sectionNo.trim(), title.trim(), sortNo, agentType));
            }
            sections.sort(Comparator.comparing(StandardTocSection::sortNo));
            return sections;
        } catch (Exception ex) {
            log.warn("TocAgent 输出解析失败，已使用默认目录。reason={}", ex.getMessage());
            return List.of();
        }
    }

    /**
     * 当模型未返回章节 Agent 类型时，通过章节号自动推断。
     */
    private String inferAgentTypeBySectionNo(String sectionNo) {
        String key = sectionToRuleKey(sectionNo);
        return switch (key) {
            case "SCOPE" -> StandardAuthorSectionAgentType.SCOPE.name();
            case "NORMATIVE_REFERENCES" -> StandardAuthorSectionAgentType.NORMATIVE_REFERENCES.name();
            case "TERMS" -> StandardAuthorSectionAgentType.TERMS.name();
            case "TECHNICAL_REQUIREMENTS" -> StandardAuthorSectionAgentType.TECHNICAL_REQUIREMENTS.name();
            case "TEST_METHOD" -> StandardAuthorSectionAgentType.TEST_METHOD.name();
            case "INSPECTION_RULE" -> StandardAuthorSectionAgentType.INSPECTION_RULE.name();
            case "MARK_PACKAGE_STORAGE" -> StandardAuthorSectionAgentType.MARK_PACKAGE_STORAGE.name();
            default -> StandardAuthorSectionAgentType.APPENDIX.name();
        };
    }

    /**
     * 默认目录模板（TocAgent 失败兜底）。
     */
    private List<StandardTocSection> defaultTocSections() {
        return List.of(
            new StandardTocSection("1", "范围", 1, StandardAuthorSectionAgentType.SCOPE.name()),
            new StandardTocSection("2", "规范性引用文件", 2, StandardAuthorSectionAgentType.NORMATIVE_REFERENCES.name()),
            new StandardTocSection("3", "术语和定义", 3, StandardAuthorSectionAgentType.TERMS.name()),
            new StandardTocSection("4", "技术要求", 4, StandardAuthorSectionAgentType.TECHNICAL_REQUIREMENTS.name()),
            new StandardTocSection("5", "试验方法", 5, StandardAuthorSectionAgentType.TEST_METHOD.name()),
            new StandardTocSection("6", "检验规则", 6, StandardAuthorSectionAgentType.INSPECTION_RULE.name()),
            new StandardTocSection("7", "标志、包装、运输和贮存", 7, StandardAuthorSectionAgentType.MARK_PACKAGE_STORAGE.name()),
            new StandardTocSection("A", "附录A（资料性）", 8, StandardAuthorSectionAgentType.APPENDIX.name())
        );
    }

    /**
     * 模型调用统一封装。
     * 若模型异常或输出为空，统一回退 fallback，保证工作流韧性。
     *
     * <p>统一封装的好处：
     * 1) 各节点不重复写 try/catch。
     * 2) 降级行为一致，便于排障与观测。
     */
    private String generateWithFallback(String agentName, String prompt, String modelName, String fallback) {
        try {
            String output = modelGateway.generate(prompt, modelName);
            if (StringUtils.hasText(output)) {
                return output.trim();
            }
            log.warn("{} 输出为空，回退默认结果", agentName);
            return fallback;
        } catch (Exception ex) {
            log.warn("{} 调用模型失败，回退默认结果。reason={}", agentName, ex.getMessage());
            return fallback;
        }
    }

    /**
     * 从 Graph 状态读取字符串键，缺失时回退默认值。
     */
    private String readStateString(OverAllState state, String key, String defaultValue) {
        if (state == null || !StringUtils.hasText(key)) {
            return defaultValue;
        }
        return state.value(key, String.class).orElse(defaultValue);
    }

    /**
     * 对象转 JSON 字符串；序列化失败时返回默认值。
     * Graph 状态中统一存放 JSON 文本，可避免复杂对象在状态快照阶段发生反序列化兼容问题。
     */
    private String writeJsonOrDefault(Object value, String defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            log.warn("Graph 节点结果 JSON 序列化失败，使用默认值。reason={}", ex.getMessage());
            return defaultValue;
        }
    }

    /**
     * 解析目录 JSON。
     */
    private List<StandardTocSection> parseTocSectionsJson(String tocJson) {
        if (!StringUtils.hasText(tocJson)) {
            return defaultTocSections();
        }
        try {
            List<StandardTocSection> parsed = objectMapper.readValue(tocJson, TOC_LIST_TYPE);
            return CollectionUtils.isEmpty(parsed) ? defaultTocSections() : parsed;
        } catch (Exception ex) {
            log.warn("Graph 目录状态解析失败，回退默认目录。reason={}", ex.getMessage());
            return defaultTocSections();
        }
    }

    /**
     * 解析章节结果 JSON。
     */
    private Map<String, StandardSectionExecutionResult> parseSectionResultMapJson(String sectionResultJson) {
        if (!StringUtils.hasText(sectionResultJson)) {
            return Map.of();
        }
        try {
            Map<String, StandardSectionExecutionResult> parsed =
                objectMapper.readValue(sectionResultJson, SECTION_RESULT_MAP_TYPE);
            return parsed == null ? Map.of() : parsed;
        } catch (Exception ex) {
            log.warn("Graph 章节状态解析失败，回退空结果。reason={}", ex.getMessage());
            return Map.of();
        }
    }

    /**
     * 尝试解析为 JSON；解析失败时返回原文本。
     * 用于兼容“结构化报告”和“纯文本报告”两种输入。
     */
    private Object parseJsonOrRaw(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return objectMapper.readValue(text, Object.class);
        } catch (Exception ignore) {
            return text;
        }
    }

    /**
     * 宽松数字转换，兼容 Number / String。
     */
    private Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String text = value.toString().trim();
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String toText(Object value) {
        return value == null ? null : value.toString();
    }

    private int countWord(String text) {
        if (!StringUtils.hasText(text)) {
            return 0;
        }
        return text.replaceAll("\\s+", "").length();
    }

    /**
     * 构建可前端展示的“思考过程快照”。
     * 这里输出的是结构化过程摘要，不暴露模型原始内部推理链。
     */
    private Map<String, Object> buildThinkingSnapshot(String stage,
                                                      String objective,
                                                      String inputs,
                                                      String strategy,
                                                      String decision,
                                                      String resultPreview) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("stage", stage);
        snapshot.put("objective", objective);
        snapshot.put("inputs", inputs);
        snapshot.put("strategy", strategy);
        snapshot.put("decision", decision);
        snapshot.put("resultPreview", resultPreview);
        snapshot.put("capturedAt", LocalDateTime.now());
        return snapshot;
    }

    private String previewText(String text, int maxLen) {
        if (!StringUtils.hasText(text)) {
            return text;
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        return trimmed.substring(0, maxLen);
    }

    private String safeText(String text, String fallback) {
        if (StringUtils.hasText(text)) {
            return text.trim();
        }
        return fallback;
    }

    /**
     * 从模型原始输出中截取 JSON 数组片段。
     */
    private String extractJsonArray(String text) {
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start < 0 || end <= start) {
            return null;
        }
        return text.substring(start, end + 1);
    }
}
