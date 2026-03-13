# Easy标准智能体标准编写方案文档（可开发版）

## 1. 文档定位

本文档用于指导后端直接开发“标准编写智能体”模块，目标是确保需求、接口、状态、数据结构、异常处理和验收口径完整一致。

适用范围：

1. `agent_backend` 后端服务
2. 前后端联调
3. 测试与验收

---

## 2. 目标与非目标

### 2.1 目标

用户输入一句话需求，例如：

```text
生成一个电动汽车充电设备能效标准
```

系统自动完成：

1. 标准结构规划
2. 章节内容生成（并行）
3. 规则校对与修正建议
4. 文档编排
5. Word 导出并返回下载地址

最终输出：`电动汽车充电设备能效标准.docx`

标准编写遵循：`GB/T 1.1—2020`。

### 2.2 非目标（Phase 1 不做）

1. 多人协同编辑
2. 审批流与版本回滚
3. 图表/公式高保真多模态排版
4. 法规自动合规审计

---

## 3. 与现有系统集成原则

本模块必须复用当前项目能力，不新增平行体系：

1. API 统一前缀：`/agent-backend`
2. 数据库：MySQL，库名 `db_standard_agent`
3. ORM：MyBatis-Plus，实体使用 Lombok
4. 异步执行：Kafka
5. 检索：复用现有文件向量索引与 RAG 能力
6. 文件导出：OSS
7. 鉴权：复用现有 JWT + Spring Security 机制

---

## 4. 总体架构

```text
用户
  -> 标准编写接口层（REST/SSE）
  -> 任务服务（创建任务/查询状态）
  -> Kafka（任务消息）
  -> Graph执行器（Plan -> Section -> Review -> Compose -> Export）
  -> Tool层（规则检索/行业检索/导出）
  -> 存储层（MySQL/ES/OSS）
```

模块分层：

1. Controller：对外接口
2. Service：业务编排
3. Graph：节点生命周期执行
4. Tool：能力调用适配层
5. Repository：数据访问
6. Infra：Kafka、OSS、模型调用、日志与监控

---

## 4.1 Multi-Agent 编排模型（Spring AI Alibaba Graph）

为避免“伪多智能体”实现，本模块采用四种官方组合模式：

1. `SequentialAgent`：主流程串行（Plan -> Review -> Compose -> Export）
2. `ParallelAgent`：章节并行写作（范围/术语/技术要求/试验方法等）
3. `LlmRoutingAgent`：路由到特定章节专家 Agent（可选）
4. `SupervisorAgent`：统一调度与收敛（可选，复杂任务启用）

建议结构：

```text
StandardAuthoringSupervisor
  -> PlanAgent (Sequential step 1)
  -> SectionParallelAgent (Parallel step)
      -> ScopeAgent
      -> ReferencesAgent
      -> TermsAgent
      -> TechnicalRequirementsAgent
      -> TestMethodAgent
      -> InspectionRuleAgent
      -> MarkPackageStorageAgent
      -> AppendixAgent
  -> ReviewAgent (Sequential step 3)
  -> ComposeAgent (Sequential step 4)
  -> ExportAgent (Sequential step 5)
```

上下文传递规范（必须落地）：

1. 每个 Agent 设置唯一 `outputKey`，禁止覆盖他人结果。
2. 共享状态统一放入 Graph `state`，通过 `stateKey` 显式读取。
3. 章节并行结果在 Join 阶段合并，合并策略必须固定（按 `section_no` 排序）。
4. 是否携带父上下文由 `includeContents` 控制，默认最小化传递。
5. 非必要不开启 `returnReasoningContents`，防止推理冗余和 token 膨胀。

---

## 4.2 Spring AI Alibaba Graph 在各 Agent 的工作机制

本节回答“Graph 在每个 Agent 上到底怎么工作”，避免只停留在流程图。

### 4.2.1 Graph 执行生命周期

每个 Agent 节点在 Graph 中都按同一生命周期运行：

1. `beforeNode`：从 `state` 读取输入键，做参数校验与缺省补全。
2. `runAgent`：执行 Agent 指令，必要时触发 Tool Calling。
3. `afterNode`：将输出写回 `state`，并更新任务进度与当前节点。
4. `onError`：记录失败原因，按策略重试或结束任务。

统一约束：

1. 读输入只读指定 `stateKey`，禁止读取无关上下文。
2. 写输出只写本节点 `outputKey`，禁止覆盖他人输出。
3. 节点必须返回结构化结果（JSON），禁止只返回自由文本。

### 4.2.2 串行与并行在 Graph 里的落地

串行链路：

```text
PlanAgent -> TocAgent -> ReviewAgent -> ComposeAgent -> ExportAgent
```

并行链路：

```text
SectionParallelAgent
  -> ScopeAgent
  -> NormativeReferencesAgent
  -> TermsAgent
  -> TechnicalRequirementsAgent
  -> TestMethodAgent
  -> InspectionRuleAgent
  -> MarkPackageStorageAgent
  -> AppendixAgent
  -> JoinNode(merge by section_no)
```

执行规则：

1. 串行节点依赖前节点输出，没有输出则不进入后续节点。
2. 并行节点共享 `planning_constraints` 与 `toc_json`，各自产出独立章节。
3. Join 阶段按 `section_no` 固定排序合并为 `section_outputs_map`。

### 4.2.3 各 Agent 与 Graph 的输入输出映射

| Agent | Graph 角色 | 读取 stateKey | 写入 outputKey | 失败处理 |
| --- | --- | --- | --- | --- |
| PlanAgent | SequentialNode | `user_input/topic/industry/standard_type` | `planning_brief/planning_constraints/planning_rule_refs` | 重试1次，失败终止任务 |
| TocAgent | SequentialNode | `planning_brief/planning_constraints` | `toc_json/section_jobs/toc_rule_check` | 重试1次，失败终止任务 |
| ScopeAgent | ParallelNode | `planning_brief/toc_json` | `section_1_scope_md/section_1_refs` | 记录章节失败，可按策略重试 |
| NormativeReferencesAgent | ParallelNode | `planning_brief/file_ids` | `section_2_normative_refs_md/section_2_refs` | 同上 |
| TermsAgent | ParallelNode | `planning_brief/section_2_normative_refs_md` | `section_3_terms_md/section_3_refs` | 同上 |
| TechnicalRequirementsAgent | ParallelNode | `planning_brief/section_3_terms_md/file_ids` | `section_4_technical_req_md/section_4_refs` | 同上 |
| TestMethodAgent | ParallelNode | `section_4_technical_req_md` | `section_5_test_method_md/section_5_refs` | 同上 |
| InspectionRuleAgent | ParallelNode | `section_4_technical_req_md/section_5_test_method_md` | `section_6_inspection_md/section_6_refs` | 同上 |
| MarkPackageStorageAgent | ParallelNode | `planning_brief/planning_constraints` | `section_7_mark_package_storage_md/section_7_refs` | 同上 |
| AppendixAgent | ParallelNode | `section_outputs_map(可延迟读取)` | `appendix_md/appendix_type` | 同上 |
| ReviewAgent | SequentialNode | `toc_json/section_outputs_map/appendix_md` | `review_report_json/review_fix_suggestions/review_passed` | 重试1次，失败终止任务 |
| ComposeAgent | SequentialNode | `toc_json/section_outputs_map/review_fix_suggestions` | `composed_markdown/composed_document_json` | 重试1次，失败终止任务 |
| ExportAgent | SequentialNode | `composed_document_json/task_no/template_path` | `export_file_name/export_oss_url/export_file_size/export_status` | 重试1次，失败保留正文 |

### 4.2.4 Tool Calling 在节点内如何工作

每个 Agent 节点内 Tool 调用都遵循同一模板：

1. 构造 Tool 入参（如 `sectionKey/query/fileIds/topK`）。
2. 执行 Tool 并拿到结构化结果。
3. 结果为空时触发降级逻辑（例如向量检索 -> 关键词检索）。
4. 将 Tool 结果与 Agent 文本生成结果一并写入 `state`。

章节节点示例（概念）：

```text
TechnicalRequirementsAgent
  -> call search_industry_standards(query="关键指标", fileIds, topK=8)
  -> call search_standard_rules(sectionKey="TECH_REQ")
  -> produce section_4_technical_req_md + section_4_refs
```

### 4.2.5 任务状态与 Graph 回调关系

状态更新与节点执行严格绑定：

1. 进入 PlanAgent 前：`PENDING -> PLANNING`
2. 进入 SectionParallelAgent 前：`PLANNING -> WRITING`
3. 并行章节全部结束后：`WRITING -> REVIEWING`
4. 进入 ComposeAgent 前：`REVIEWING -> COMPOSING`
5. 进入 ExportAgent 前：`COMPOSING -> EXPORTING`
6. 导出成功：`EXPORTING -> SUCCESS`
7. 任一关键节点异常：`* -> FAILED`

进度建议：

1. `Plan/Toc` 完成后 15%
2. 章节并行按完成比例累计到 70%
3. `Review` 完成后 80%
4. `Compose` 完成后 90%
5. `Export` 完成后 100%

### 4.2.6 并行章节失败策略（Graph 级）

1. 某章节失败且可重试：仅重跑该章节节点，不重跑全部章节。
2. 某章节失败且超过重试：记录到 `section_errors`。
3. 若 `section_errors` 非空：
   - 严格模式：任务直接 `FAILED`。
   - 宽松模式：进入 `ReviewAgent`，在报告中标红缺失章节（Phase 2 可启用）。

### 4.2.7 实现注意事项（必须遵守）

1. 每个 Agent 输出必须可落库，禁止只在内存存在。
2. 并行节点写库必须带 `task_no + section_no` 唯一键，避免重复写入。
3. Graph 节点日志统一打印 `taskNo/currentNode/elapsedMs`。
4. 所有节点必须支持超时中断，防止任务长期卡住。
5. ExportAgent 失败不回滚正文，允许“单独重试导出”。

---

## 5. Graph 节点与 Agent 逐步工作机制

本节定义每个 Agent 的“输入 -> 处理 -> 工具 -> 输出”，用于直接指导编码。

### 5.1 PlanAgent（任务规划 Agent）

职责：把用户一句话需求标准化为“可执行写作任务”。

输入（state）：

1. `user_input`：用户原始输入
2. `topic`：标准主题
3. `industry`：行业
4. `standard_type`：标准类型

处理步骤：

1. 提取主题边界（设备范围、对象、目的）
2. 判断标准类型（能效/安全/方法等）
3. 生成写作约束（术语风格、编号规则、引用风格）
4. 形成统一任务上下文

工具调用：

1. `search_standard_rules`（按标准类型拉取基础规则）

输出（state）：

1. `planning_brief`：任务规划摘要
2. `planning_constraints`：写作约束列表
3. `planning_rule_refs`：本节点引用规则

### 5.2 TocAgent（目次/目录 Agent）

职责：产出固定章节目录，明确章节编号与并行任务清单。

输入（state）：

1. `planning_brief`
2. `planning_constraints`
3. `planning_rule_refs`

处理步骤：

1. 基于 GB/T 1.1 生成标准目录草案
2. 校验章节完整性与编号连续性
3. 产出章节执行清单（section jobs）

输出（state）：

1. `toc_json`：目录 JSON
2. `section_jobs`：章节任务数组
3. `toc_rule_check`：目录规则校验结果

目录示例：

```json
[
  {"sectionNo":"1","sectionTitle":"范围"},
  {"sectionNo":"2","sectionTitle":"规范性引用文件"},
  {"sectionNo":"3","sectionTitle":"术语和定义"},
  {"sectionNo":"4","sectionTitle":"技术要求"},
  {"sectionNo":"5","sectionTitle":"试验方法"},
  {"sectionNo":"6","sectionTitle":"检验规则"},
  {"sectionNo":"7","sectionTitle":"标志、包装、运输和贮存"},
  {"sectionNo":"A","sectionTitle":"附录A（资料性）"}
]
```

### 5.3 SectionParallelAgent（章节并行总控 Agent）

职责：并行触发各章节专家 Agent，并负责结果汇总。

输入（state）：

1. `toc_json`
2. `section_jobs`
3. `planning_constraints`

处理步骤：

1. 将章节任务分发给对应专家 Agent
2. 每个专家 Agent 独立生成章节正文
3. 汇总章节结果并按 `section_no` 排序

输出（state）：

1. `section_outputs_map`：各章节正文与元数据
2. `section_errors`：失败章节列表
3. `section_refs_all`：章节证据集合

### 5.4 ScopeAgent（范围 Agent）

职责：编写“1 范围”章节。

输入（state）：

1. `planning_brief`
2. `planning_constraints`
3. `toc_json`

处理步骤：

1. 确定适用对象、适用场景、边界条件
2. 输出“规定内容 + 不适用内容（可选）”
3. 校验语言不出现技术细则（避免越界写入第4章内容）

工具调用：

1. `search_standard_rules`（范围章节规则）

输出（state）：

1. `section_1_scope_md`
2. `section_1_refs`

### 5.5 NormativeReferencesAgent（规范性引用文件 Agent）

职责：编写“2 规范性引用文件”章节。

输入（state）：

1. `planning_brief`
2. `planning_constraints`
3. `file_ids`（可选）

处理步骤：

1. 检索候选标准号/标准名
2. 去重与有效性检查（编号、发布状态、与主题相关性）
3. 生成规范性引用文件清单

工具调用：

1. `search_industry_standards`（按“引用文件”意图检索）
2. `search_standard_rules`（引用格式规则）

输出（state）：

1. `section_2_normative_refs_md`
2. `section_2_refs`

### 5.6 TermsAgent（术语和定义 Agent）

职责：编写“3 术语和定义”章节。

输入（state）：

1. `planning_brief`
2. `section_2_normative_refs_md`

处理步骤：

1. 识别本标准关键术语
2. 每个术语按“术语名 + 英文 + 定义”三段式输出
3. 校验术语不与技术要求内容混写

工具调用：

1. `search_standard_rules`（术语章节规则）
2. `search_industry_standards`（术语语义参考）

输出（state）：

1. `section_3_terms_md`
2. `section_3_refs`

### 5.7 TechnicalRequirementsAgent（技术要求 Agent）

职责：编写“4 技术要求”章节。

输入（state）：

1. `planning_brief`
2. `section_3_terms_md`
3. `file_ids`（可选）

处理步骤：

1. 输出基本要求、分级要求、关键指标要求
2. 指标必须具备可验证描述（避免模糊表述）
3. 与试验方法章节保持一一对应关系

工具调用：

1. `search_industry_standards`（技术证据检索）
2. `search_standard_rules`（指标写作与规范性措辞）

输出（state）：

1. `section_4_technical_req_md`
2. `section_4_refs`

### 5.8 TestMethodAgent（试验方法 Agent）

职责：编写“5 试验方法”章节。

输入（state）：

1. `section_4_technical_req_md`
2. `planning_constraints`

处理步骤：

1. 为每个关键指标定义试验条件、步骤、判定
2. 保证方法可复现（环境、设备、步骤完整）
3. 与技术要求中指标一一映射

工具调用：

1. `search_industry_standards`
2. `search_standard_rules`

输出（state）：

1. `section_5_test_method_md`
2. `section_5_refs`

### 5.9 InspectionRuleAgent（检验规则 Agent）

职责：编写“6 检验规则”章节。

输入（state）：

1. `section_4_technical_req_md`
2. `section_5_test_method_md`

处理步骤：

1. 定义检验分类（出厂/型式/抽样）
2. 定义抽样规则与判定规则
3. 校验与试验方法章节一致

工具调用：

1. `search_standard_rules`
2. `search_industry_standards`

输出（state）：

1. `section_6_inspection_md`
2. `section_6_refs`

### 5.10 MarkPackageStorageAgent（标志包装运输贮存 Agent）

职责：编写“7 标志、包装、运输和贮存”章节。

输入（state）：

1. `planning_brief`
2. `planning_constraints`

处理步骤：

1. 生成标志与标签要求
2. 生成包装与运输条件
3. 生成贮存环境要求

工具调用：

1. `search_standard_rules`
2. `search_industry_standards`

输出（state）：

1. `section_7_mark_package_storage_md`
2. `section_7_refs`

### 5.11 AppendixAgent（附录 Agent）

职责：按需要生成附录（资料性/规范性）。

输入（state）：

1. 各章节正文
2. 校对建议（可选）

处理步骤：

1. 判断是否需要附录
2. 生成附录标题与结构
3. 输出附录正文并标明附录类型

输出（state）：

1. `appendix_md`
2. `appendix_type`

### 5.12 ReviewAgent（标准校对 Agent）

职责：对完整草案做规范校对。

输入（state）：

1. `toc_json`
2. `section_outputs_map`
3. `appendix_md`

处理步骤：

1. 校验目录完整性与编号一致性
2. 校验术语三段式、引用格式、章节语气一致性
3. 产出问题清单与修正建议（严重级别）

输出（state）：

1. `review_report_json`
2. `review_fix_suggestions`
3. `review_passed`（布尔值）

### 5.13 ComposeAgent（文档编排 Agent）

职责：组装最终标准文稿。

输入（state）：

1. `toc_json`
2. 各章节 markdown
3. `appendix_md`
4. `review_fix_suggestions`

处理步骤：

1. 按目录顺序拼接正文
2. 应用必要修正建议
3. 生成导出所需结构化内容

输出（state）：

1. `composed_markdown`
2. `composed_document_json`

### 5.14 ExportAgent（Word 生成 Agent）

职责：生成 Word 并上传 OSS。

输入（state）：

1. `composed_document_json`
2. `task_no`
3. `template_path`

处理步骤：

1. 模板渲染（标题、目录、章节、附录）
2. 生成 docx 文件
3. 上传 OSS 并回写导出记录

工具调用：

1. `generate_word_document`

输出（state）：

1. `export_file_name`
2. `export_oss_url`
3. `export_file_size`
4. `export_status`

---

## 6. 状态机设计

### 6.1 任务状态（Task）

1. `PENDING`：已入库，待消费
2. `PLANNING`：目录规划中
3. `WRITING`：章节生成中
4. `REVIEWING`：校对中
5. `COMPOSING`：文稿编排中
6. `EXPORTING`：导出中
7. `SUCCESS`：完成
8. `FAILED`：失败
9. `CANCELED`：已取消

### 6.2 章节状态（Section）

1. `PENDING`
2. `RUNNING`
3. `SUCCESS`
4. `FAILED`

### 6.3 导出状态（Export）

1. `PENDING`
2. `RUNNING`
3. `SUCCESS`
4. `FAILED`

状态流转原则：

1. 节点开始前更新任务状态与 `current_node`
2. 节点完成后更新 `progress_percent`
3. 任一节点异常，任务置 `FAILED` 并记录 `error_message`

---

## 7. 对外 API 契约

统一：

1. Base URL：`http://localhost:38888/agent-backend`
2. 鉴权：`Authorization: Bearer <token>`
3. 返回：`ApiResponse<T>`

### 7.1 创建任务

- 方法：`POST`
- 路径：`/standard-authoring/tasks`

请求示例：

```json
{
  "topic": "电动汽车充电设备能效标准",
  "industry": "电动汽车充电设备",
  "standardType": "能效标准",
  "conversationId": 1001,
  "fileIds": [10001, 10002],
  "mode": "AUTO",
  "autoExportWord": true
}
```

响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_1A2B3C4D",
    "status": "PENDING",
    "progressPercent": 0
  },
  "timestamp": "2026-03-11T14:00:00+08:00"
}
```

### 7.2 查询任务详情

- 方法：`GET`
- 路径：`/standard-authoring/tasks/{taskNo}`

### 7.3 查询章节列表

- 方法：`GET`
- 路径：`/standard-authoring/tasks/{taskNo}/sections`

### 7.4 查询章节详情

- 方法：`GET`
- 路径：`/standard-authoring/tasks/{taskNo}/sections/{sectionNo}`

### 7.5 手动触发导出

- 方法：`POST`
- 路径：`/standard-authoring/tasks/{taskNo}/export-word`

### 7.6 查询导出结果

- 方法：`GET`
- 路径：`/standard-authoring/tasks/{taskNo}/export`

### 7.7 SSE 进度流（建议）

- 方法：`GET`
- 路径：`/standard-authoring/tasks/{taskNo}/stream`
- 事件：`start -> node -> progress -> section -> end`
- 异常事件：`error`

### 7.8 取消任务（建议）

- 方法：`POST`
- 路径：`/standard-authoring/tasks/{taskNo}/cancel`

---

## 8. Tool 契约

### 8.1 `search_standard_rules`

用途：检索 GB/T 1.1 规则与章节写作约束。

入参：

```json
{
  "sectionKey": "TERMS",
  "keyword": "术语定义格式",
  "topK": 5
}
```

出参：

```json
{
  "items": [
    {
      "ruleCode": "RULE_TERMS_001",
      "ruleTitle": "术语三段式",
      "ruleContent": "术语、英文、定义必须完整"
    }
  ]
}
```

### 8.2 `search_industry_standards`

用途：从行业文件向量索引检索证据片段。

入参：

```json
{
  "query": "能效等级判定",
  "fileIds": [10001, 10002],
  "topK": 8
}
```

出参：

```json
{
  "items": [
    {
      "fileId": 10001,
      "fileName": "xxx.pdf",
      "pageNo": 12,
      "chunkId": "FILE_10001_58",
      "score": 0.91,
      "content": "..."
    }
  ]
}
```

### 8.3 `generate_word_document`

用途：将编排后的文稿生成 DOCX 并上传 OSS。

入参：

```json
{
  "taskNo": "STD_AUTH_20260311_1A2B3C4D",
  "title": "电动汽车充电设备能效标准",
  "sections": [
    { "sectionNo": "1", "sectionTitle": "范围", "content": "..." }
  ]
}
```

出参：

```json
{
  "fileName": "电动汽车充电设备能效标准.docx",
  "ossUrl": "https://xxx.oss-cn-hangzhou.aliyuncs.com/standard/generated/...docx",
  "fileSize": 102400
}
```

---

## 9. 数据库设计（可执行）

本方案对应 SQL 文件：

`agent_backend/src/main/resources/sql/mysql/05_create_standard_authoring_tables.sql`

核心表：

1. `t_standard_author_rule`：规则库
2. `t_standard_author_template`：模板库
3. `t_standard_author_task`：任务主表
4. `t_standard_author_section`：章节结果表
5. `t_standard_author_reference`：引用证据表
6. `t_standard_author_export`：导出记录表

字段规范：

1. 主键统一 `BIGINT UNSIGNED AUTO_INCREMENT`
2. 审计字段统一 `created_at/updated_at/is_deleted`
3. `task_no` 全局唯一
4. 章节唯一键：`(task_no, section_no)`

---

## 10. 关键配置

```yaml
agent:
  standard-authoring:
    enabled: true
    kafka-topic: agent.standard.authoring.task
    consumer-group: standard-agent-authoring-workers
    max-section-parallelism: 4
    default-top-k: 8
    section-timeout-seconds: 120
    task-timeout-seconds: 1800
    export:
      template-path: classpath:templates/standard_template.docx
      oss-prefix: standard/generated
```

模型配置：

1. 聊天模型与 Embedding 模型分别独立配置
2. 章节生成默认 `temperature=0.3`
3. 每章最大 token 与总上下文预算必须可配置

---

## 11. 异常与回退策略

1. 规则检索失败：回退 DB 规则表；仍失败则记录警告并继续。
2. 向量检索为空：回退关键词检索；仍为空则在章节标注“证据不足”。
3. 单章节超时：重试最多 2 次；仍失败则任务失败。
4. 导出失败：导出状态置 `FAILED`，允许单独重试导出。
5. Kafka 消费重复：基于 `task_no` 做幂等锁，避免重复执行。

---

## 12. 安全与权限

1. 任务、文件、导出结果必须按 `user_id` 隔离。
2. Tool 层禁止跨用户读取文件数据。
3. Prompt 注入防护：对用户输入进行长度限制与危险指令过滤。
4. 导出文件 URL 建议使用签名 URL（可配置有效期）。

---

## 13. 日志与监控

日志要求：

1. 全链路打印 `taskNo`
2. 节点开始/结束/耗时/失败原因必须记录
3. 章节级日志包含 `sectionNo` 与重试次数

关键指标：

1. `standard_author_task_duration_seconds`
2. `standard_author_task_failed_total`
3. `standard_author_section_retry_total`
4. `standard_author_export_failed_total`
5. `standard_author_rag_empty_total`

---

## 14. 测试与验收

### 14.1 测试范围

1. 单元测试：节点逻辑、状态流转、模板渲染
2. 集成测试：Kafka 消费、ES 检索、OSS 上传
3. 接口测试：创建任务、查询进度、查看章节、导出查询
4. E2E：从创建到导出的完整链路

### 14.2 验收标准

1. 创建任务后 1 秒内返回 `taskNo`
2. 任务状态可正常推进，不长期停留 `PENDING`
3. 成功任务可查到章节与导出地址
4. 失败任务必须可见明确错误信息
5. 权限校验通过，用户不能访问他人任务

---

## 15. 分阶段实施计划

### Phase 1（必须）

1. 任务接口 + 状态查询
2. Kafka 异步执行主链路
3. Plan/Section/Review/Compose/Export 五节点跑通
4. Word 导出 + OSS 回写
5. 基础日志与监控

### Phase 2（增强）

1. 章节手工编辑与重生成
2. 质量评分与自动修订
3. 审批流与版本管理

---

## 16. 开发前检查清单

- [ ] 已执行 `05_create_standard_authoring_tables.sql`
- [ ] Kafka 主题 `agent.standard.authoring.task` 已创建
- [ ] ES 文件向量索引可按 `fileIds` 过滤检索
- [ ] OSS 配置与模板文件可用
- [ ] 模型与向量配置已在 `application.yml` 完成
- [ ] 前端已确认接口契约与状态字段

（文档完）
