# Easy标准智能体 - 多PDF智能处理方案（Agent + Tool Calling 可落地版）

## 1. 背景与核心问题

在多 PDF 场景下，用户问题类型差异很大，例如：

1. 查看某个文件的某段内容
2. 总结一篇长文档
3. 对比多份标准的差异
4. 基于多个文件做综合问答

如果统一采用“把全部内容直接喂给模型”的方式，会产生以下问题：

1. 上下文超长，成本和时延高
2. 关键信息被稀释，回答准确率下降
3. 多文件任务无法精确溯源（不知道引用来自哪里）
4. 系统可观测性差，难以排障和优化

因此必须采用分层处理：**意图识别 -> Tool 精确取数 -> LLM 组织输出**。

---

## 2. 目标与非目标

### 2.1 目标

1. 支持多 PDF 场景下的准确问答、摘要和对比。
2. 避免全量喂料，改为最小必要上下文策略。
3. 所有答案可追溯到具体文件与页码（可引用）。
4. 支持失败回退、缓存复用、性能可观测。

### 2.2 非目标

1. 不在本阶段实现复杂多模态图表理解增强（先用 OCR 结构化结果）。
2. 不在本阶段引入外部重排模型服务（先用规则 + 相似度融合）。
3. 不在本阶段改动底层向量存储引擎（沿用当前 ES 能力）。

---

## 3. 总体架构（可行）

你提出的流程是正确的主干：

用户问题 -> Agent(LLM) -> Tool Calling -> 程序执行Tool -> 返回结果 -> LLM生成最终答案

为了可生产，需要补 3 层：

1. 意图路由层（决定调用哪些 Tool）
2. 上下文装配层（控制 token 与证据质量）
3. 回退与保护层（失败降级、超时保护、权限校验）

建议流程如下：

```mermaid
flowchart TD
    A["用户问题"] --> B["Agent Router(LLM/规则)"]
    B --> C["任务类型判定<br/>LOOKUP / QA / SUMMARY / COMPARE"]
    C --> D["Tool Planner"]
    D --> E["Tool Executor"]
    E --> F["结果标准化与证据聚合"]
    F --> G["上下文装配(Token预算/去重/排序)"]
    G --> H["LLM答案生成(含引用)"]
    H --> I["返回前端"]
```

---

## 4. 问题类型与处理策略

### 4.1 LOOKUP（精确查看）

用户特征：

1. “第 3 页写了什么”
2. “帮我看某文件第 5 章”

策略：

1. 先锁定 `fileId`
2. 按页码/章节/关键词进行结构化内容查询
3. LLM只做解释与改写，不做开放生成

### 4.2 QA（问答）

用户特征：

1. “该标准对 XXX 有什么要求”
2. “A 文件是否提到 Y”

策略：

1. 文件候选过滤（用户指定文件优先）
2. 文件内混合检索（向量 + 关键词）
3. TopK 证据片段送 LLM 回答

### 4.3 SUMMARY（总结）

用户特征：

1. “总结这篇文档”
2. “提炼 5 条要点”

策略（Map-Reduce）：

1. 分段摘要（Map）
2. 汇总去重（Reduce）
3. 输出结构化摘要（主题、要点、风险、建议）

### 4.4 COMPARE（对比）

用户特征：

1. “对比 A 与 B 的差异”
2. “哪一份更严格”

策略：

1. 按主题在每份文件内分别检索证据
2. 统一维度表格化对齐（范围、术语、要求、指标）
3. LLM基于证据生成差异结论

---

## 5. Tool 契约设计（建议）

以下 Tool 由程序实现，Agent 仅负责选择与编排：

### 5.1 `file_search`

用途：按文件名、标签、时间、状态筛选文件列表。

入参：

```json
{
  "keyword": "IATF",
  "parseStatus": 2,
  "pageNo": 1,
  "pageSize": 20
}
```

出参（示例）：

```json
{
  "records": [
    {"fileId": 101, "fileName": "IATF16949.pdf", "vectorStatus": "READY"}
  ]
}
```

### 5.2 `file_content_lookup`

用途：按 `fileId + pageNo/contentType/keyword` 精确取段。

### 5.3 `file_vector_retrieve`

用途：在指定文件集内做语义检索（必须支持 `fileIds` 过滤）。

入参建议：

```json
{
  "query": "不合格品控制要求",
  "fileIds": [101, 102],
  "topK": 8
}
```

### 5.4 `file_metadata_get`

用途：读取 OCR/Markdown/统计元数据（解析引擎、页数、分块数）。

### 5.5 `file_summary_build`（可选异步）

用途：长文档分段摘要并回传任务结果。

---

## 6. 上下文装配策略（关键）

目标：LLM 输入只保留“最相关 + 可证明”的上下文。

### 6.1 裁剪规则

1. 先按文件过滤，再检索片段
2. `topK` 默认 5~8（问答），摘要可适当提高
3. 去重：相似片段只保留得分最高
4. 每片段最大字符数限制（如 800~1200）
5. 总上下文最大字符数限制（如 6k~12k）

### 6.2 证据格式

建议统一证据结构，供 LLM 引用：

```json
{
  "fileId": 101,
  "fileName": "IATF16949.pdf",
  "pageNo": 12,
  "chunkId": "FILE_101_35",
  "score": 0.89,
  "content": "......"
}
```

---

## 7. 回答生成约束（Prompt 规则）

对最终 LLM 约束：

1. 仅基于 Tool 返回证据回答
2. 证据不足时明确说明“未检索到充分依据”
3. 输出建议必须区分“原文事实”与“模型建议”
4. 回答中附引用列表（文件名 + 页码）

---

## 8. 失败回退与保护策略

### 8.1 失败回退

1. 向量检索失败 -> 回退关键词检索
2. 单 Tool 超时 -> 降级为较小范围检索
3. 多 Tool 部分失败 -> 返回可用部分并提示缺失

### 8.2 保护策略

1. Token 预算硬限制（超限自动裁剪）
2. Tool 调用次数限制（如单请求最多 6 次）
3. 并发限流与超时中断（避免雪崩）
4. 权限校验：只能访问当前用户有权限的文件

---

## 9. 缓存策略

### 9.1 缓存对象

1. 查询改写结果（query normalize）
2. 检索结果（query + fileIds + topK）
3. 文档分段摘要结果
4. 频繁读取的文件元数据

### 9.2 缓存键建议

`RAG:{tenant}:{user}:{hash(query|fileIds|topK|version)}`

### 9.3 失效策略

1. 文件重解析后，按 `fileId` 维度主动失效
2. 索引版本切换后，按 `indexVersion` 全局失效

---

## 10. 观测与评估指标

### 10.1 运行指标

1. 路由命中率（各意图占比）
2. Tool 成功率 / 超时率 / 平均耗时
3. 检索召回质量（命中片段数、平均分）
4. 单请求 token 消耗与成本

### 10.2 质量指标

1. 答案可追溯率（带引用比例）
2. 人工评测准确率
3. 幻觉率（无证据结论占比）

---

## 11. 与当前项目的落地映射

你当前项目已有基础可直接复用：

1. 文件解析与维护：`/agent-backend/file/*`
2. 向量检索能力：`VectorIndexStore` + ES
3. RAG 流式链路：`rag-ask-stream`
4. Kafka 异步机制：任务投递与消费

本方案优先做“路由 + Tool 层”，而不是重构底层。

---

## 12. 建议接口清单（新增）

### 12.1 Agent入口

`POST /agent-backend/agent/query`

请求：

```json
{
  "question": "请对比A与B在不合格品控制方面的差异",
  "fileIds": [101, 102],
  "mode": "AUTO"
}
```

响应：

```json
{
  "intent": "COMPARE",
  "answer": "...",
  "references": [
    {"fileId": 101, "pageNo": 12, "chunkId": "FILE_101_35"},
    {"fileId": 102, "pageNo": 9, "chunkId": "FILE_102_21"}
  ],
  "toolTrace": [
    {"tool": "file_vector_retrieve", "costMs": 128}
  ]
}
```

### 12.2 Tool网关（内部）

建议内置服务层方法，不建议对外暴露完整 Tool 接口，避免被前端误用。

---

## 13. 分阶段实施计划

### Phase 1（快速上线）

1. 实现意图路由（规则优先 + LLM辅助）
2. 接入 `file_search / file_content_lookup / file_vector_retrieve`
3. 统一证据结构 + 引用输出

### Phase 2（稳定性）

1. 补齐缓存层
2. 加入降级与超时保护
3. 指标埋点与看板

### Phase 3（质量提升）

1. 引入重排策略（可选）
2. 对比与摘要的模板优化
3. 自动评测集与回归测试

---

## 14. 验收标准（建议）

1. 单文件问答平均响应 < 8s（P95）
2. 多文件对比平均响应 < 15s（P95）
3. 引用可追溯率 >= 95%
4. 无证据幻觉率 <= 5%
5. Tool 调用成功率 >= 99%

---

## 15. 结论

你的主流程方案方向正确。  
要从“可用”升级到“可生产”，关键是把 **路由、检索裁剪、证据约束、回退策略** 四件事做完整。  

采用本方案后，可以在不改动现有底座（文件解析、向量库、RAG）的前提下，显著提升多 PDF 任务的准确性、性能与可维护性。

---

## 16. Phase 1 实现落地（已按后端代码实现）

### 16.1 新增入口

- `POST /agent-backend/agent/query-stream`
- 仅支持 SSE 流式返回
- 请求参数：`question/mode/fileIds/conversationId/topK`

### 16.2 运行时流程

```mermaid
flowchart TD
    A[前端请求 query-stream] --> B[鉴权 + 参数校验]
    B --> C[意图路由]
    C --> C1[规则命中]
    C --> C2[规则未命中: LLM分类]
    C1 --> D[文件范围确定 file_search]
    C2 --> D
    D --> E{意图分支}
    E -->|LOOKUP| F[file_content_lookup]
    E -->|QA| G[file_vector_retrieve]
    E -->|SUMMARY/COMPARE| G
    E -->|SUMMARY/COMPARE| H[file_metadata_get]
    G --> I[向量为空?]
    I -->|是| J[回退关键词检索]
    I -->|否| K[证据汇总]
    J --> K
    F --> K
    H --> K
    K --> L[context_assembly 按预算裁剪]
    L --> M[PromptBuilder 按意图模板组装]
    M --> N[ModelHookManager.generateStream]
    N --> O[delta 流式输出]
    N --> P[after hook 持久化会话记忆]
    O --> Q[references]
    Q --> R[end]
```

### 16.3 SSE 事件时序（最终版）

1. `start`
2. `intent`
3. `tool_trace`（每个 Tool 结束后立即发送）
4. `delta`（模型增量输出）
5. `references`
6. `end`

异常时：`error`

### 16.4 异常与降级分支

1. 意图分类失败：回退 `QA`
2. 未传 `fileIds`：自动筛选当前用户“解析成功 + 有向量分块”的文件
3. 向量检索空结果：自动回退关键词检索
4. 单 Tool 超时：标记 `tool_trace.status=TIMEOUT`，继续返回部分结果
5. 证据超预算：`context_assembly` 记录降级并按优先级裁剪

### 16.5 向量过滤实现说明

已在向量存储层新增过滤检索能力：

- `VectorIndexStore.search(index, vector, topK, sourceType, sourceIds)`
- Elasticsearch 的 `knn_hnsw` 与 `script_score` 两种 DSL 均支持
  - `source_type = FILE`
  - `source_id IN fileIds`

这样可保证多PDF问答仅在目标文件范围内召回，避免跨文件误召回。

### 16.6 会话与文件关联落地

为支持“一个会话持续围绕一批文件对话”的场景，新增关系表：

- `conversation_file_rel`
  - `conversation_id`：会话ID
  - `file_id`：文件ID
  - `bind_source`：关联来源（默认 `AGENT_QUERY`）
  - `is_deleted`：逻辑删除标记

运行策略：

1. 当调用 `/agent-backend/agent/query-stream` 且传入 `conversationId` 时，系统会将本次实际命中的文件集合自动绑定到会话。
2. 当文件在文件维护模块被逻辑删除时，会同步将关联关系逻辑失效，避免会话继续引用无效文件。
