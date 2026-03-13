
# Easy标准智能体RAG检索增强模块设计文档

---

# 一、模块背景

在标准行业问答场景中，大模型自身的知识并不包含企业内部标准数据，因此直接向大模型提问会出现以下问题：

* 回答不准确
* 产生幻觉
* 无法引用标准条款

为了解决这一问题，需要引入 **RAG（Retrieval-Augmented Generation）检索增强生成技术**。

RAG 的核心思想是：

1. 从知识库中检索相关内容
2. 将检索到的内容作为上下文
3. 再让大模型生成回答

这样可以让 AI 的回答 **基于真实标准数据**，从而提升回答准确性。 ([Spring AI Alibaba][2])

---

# 二、RAG 架构选择

本系统采用：

**Two-Step RAG（两步 RAG）**

原因：

* 架构简单
* 延迟稳定
* 易于工程化
* 非 Agent 决策型流程

两步 RAG 流程：

```
用户问题
   │
   ▼
向量检索（Vector Search）
   │
   ▼
获取相关文档
   │
   ▼
Prompt 组装
   │
   ▼
LLM生成回答
```

两步 RAG 的特点：

| 特性   | 说明       |
| ---- | -------- |
| 控制性  | 高        |
| 灵活性  | 中        |
| 延迟   | 可预测      |
| 适用场景 | 文档问答、知识库 |

Spring AI Alibaba 已提供：

* RetrievalAugmentationAdvisor
* QuestionAnswerAdvisor
* MessagesModelHook

用于实现 RAG。 ([Spring AI Alibaba][1])

---

# 三、系统整体架构

RAG 模块在系统中的位置：

```
用户问题
   │
   ▼
AI Agent
   │
   ▼
RAG检索模块
   │
   ├── 向量检索 (Elasticsearch)
   │
   ▼
检索结果
   │
   ▼
Prompt构建
   │
   ▼
LLM生成
   │
   ▼
最终回答
```

模块划分：

| 模块               | 作用        |
| ---------------- | --------- |
| Query Parser     | 用户问题处理    |
| Vector Retrieval | 向量检索      |
| Context Builder  | 构建上下文     |
| Prompt Builder   | 生成 Prompt |
| LLM Generator    | 调用模型      |

---

# 四、数据来源

RAG 使用以下数据：

### 1 标准元数据

来源：

```
drms_standard_middle_sync
```

用于回答：

* 标准是什么
* 标准发布日期
* 标准适用范围

---

### 2 标准条款内容

来源：

```
标准条款表
```

用于回答：

* 技术要求
* 标准规定
* 条款说明

---

### 3 OCR 解析文档

来源：

```
GLM-OCR 解析 PDF
```

用于补充：

* 标准正文
* 表格内容
* 图片文字

---

# 五、RAG 检索流程

完整检索流程如下：

### Step1 用户问题输入

示例：

```
GB/T 12345 对电机效率有什么要求？
```

---

### Step2 向量化用户问题

将问题转为 embedding：

```
query_embedding = embeddingModel.embed(question)
```

---

### Step3 向量检索

在 Elasticsearch 中执行相似度搜索：

```
topK = 5
```

返回：

```
DocumentChunk
```

示例：

```
[
  chunk1,
  chunk2,
  chunk3,
  chunk4,
  chunk5
]
```

---

### Step4 文档重排（可选）

如果需要提高准确率，可以增加：

**ReRank 模型**

流程：

```
Vector Top10
     │
     ▼
ReRank
     │
     ▼
Top5
```

---

### Step5 构建上下文

将检索到的文档拼接：

```
context = chunk1 + chunk2 + chunk3 + chunk4 + chunk5
```

示例：

```
标准：GB/T XXXX
条款：电机效率不得低于90%
说明：测试条件为额定功率
```

---

### Step6 Prompt 构建

Prompt 模板：

```
你是一个标准行业助手。

请根据以下标准内容回答问题。

如果标准中没有相关信息，请说明未找到相关条款。

【标准内容】
{context}

【用户问题】
{question}

请给出答案，并引用标准条款。
```

---

### Step7 LLM 生成答案

调用模型：

```
chatModel.call(prompt)
```

生成回答。

---

# 六、Spring AI Alibaba 实现方式

本系统采用：

**MessagesModelHook 实现 RAG**

原因：

* 可以在模型调用前自动检索
* 可以动态注入上下文
* 与 Agent 兼容

Hook 执行流程：

```
用户消息
   │
   ▼
MessagesModelHook
   │
   ├── 向量检索
   ├── 拼接Context
   └── 修改Prompt
   │
   ▼
LLM调用
```

Hook 执行位置：

```
BEFORE_MODEL
```

作用：

在模型调用前插入 RAG。

---

# 七、RAG 参数配置

推荐配置：

| 参数            | 建议值         |
| ------------- | ----------- |
| TopK          | 5           |
| 最大上下文         | 3000 tokens |
| Chunk大小       | 500 tokens  |
| Chunk overlap | 50 tokens   |

---

# 八、索引结构

Elasticsearch 向量索引：

### 标准元数据索引

```
standard_meta_index
```

字段：

```
id
standard_no
standard_name
text
embedding
```

---

### 标准条款索引

```
standard_clause_index
```

字段：

```
id
standard_no
clause_no
text
embedding
```

---

# 九、结果可追溯设计

为了实现：

**标准回答可追溯**

系统必须返回：

```
{
  answer: "...",
  references: [
    {
      standard: "GB/T 12345",
      clause: "5.2",
      text: "..."
    }
  ]
}
```

---

# 十、性能优化

建议优化：

### 1 检索缓存

Redis 缓存：

```
query → topK结果
```

---

### 2 混合检索

组合：

```
向量检索 + 关键词检索
```

提高召回率。

---

### 3 Token 控制

限制：

```
max_context_tokens
```

防止 prompt 过大。

---

# 十一、未来升级方向

未来可以升级：

### Agentic RAG

Agent 自动判断：

```
是否需要检索
```

---

### 多知识库 RAG

例如：

```
标准库
技术文档库
企业规范库
```

---

### 多轮RAG

对复杂问题：

```
多轮检索
```

---

# 十二、总结

本模块实现：

**标准行业知识库 RAG 系统**

核心能力：

* 向量检索
* 上下文增强
* 标准条款引用
* AI 生成回答

技术方案：

```
Spring AI Alibaba
+ Elasticsearch VectorStore
+ MessagesModelHook
+ Two-Step RAG
```

---

# 十三、基于当前代码的RAG执行流程（流式接口）

本节不是抽象方案，而是和当前后端代码一一对应的“真实执行路径”。

当前 RAG 对外接口：

```text
POST /agent-backend/chat/rag-ask-stream
```

对应入口类：

```text
ChatController.ragAskStream(...)
→ ChatServiceImpl.ragAskStream(...)
→ ModelHookManager.generateStream(...)
→ RagRetrievalModelHook.before(...)
→ RagRetrievalServiceImpl.retrieve(...)
```

## 13.1 代码流程图（总览）

```mermaid
flowchart TD
    A["前端请求<br/>POST /agent-backend/chat/rag-ask-stream"] --> B["Controller<br/>ChatController.ragAskStream"]
    B --> C["Service<br/>ChatServiceImpl.ragAskStream"]
    C --> D["SSE开始事件<br/>event:start"]
    C --> E["ModelHook调度<br/>ModelHookManager.generateStream"]
    E --> F["RAG前置Hook<br/>RagRetrievalModelHook.before"]
    F --> G["检索服务<br/>RagRetrievalServiceImpl.retrieve"]
    G --> H1["问题向量化<br/>VectorEmbeddingService.embed"]
    G --> H2["元数据检索<br/>VectorIndexStore.search(metaAlias)"]
    G --> H3["条款检索<br/>VectorIndexStore.search(clauseAlias)"]
    H2 --> I["命中合并/去重/阈值过滤"]
    H3 --> I
    I --> J["构建上下文context + 引用references"]
    J --> K["回写Hook上下文<br/>setRagContext/setRagReferences/setPrompt"]
    K --> L["模型流式生成<br/>ModelGateway.generateStream"]
    L --> M["SSE增量事件<br/>event:delta"]
    L --> N["after生命周期Hooks"]
    N --> O["SSE引用事件<br/>event:references"]
    O --> P["SSE结束事件<br/>event:end"]
    C -.异常.-> Q["SSE错误事件<br/>event:error"]
```

## 13.2 时序图（流式返回细节）

```mermaid
sequenceDiagram
    participant U as Frontend
    participant C as ChatController
    participant S as ChatServiceImpl
    participant M as ModelHookManager
    participant H as RagRetrievalModelHook
    participant R as RagRetrievalServiceImpl
    participant V as VectorIndexStore
    participant G as ModelGateway

    U->>C: POST /chat/rag-ask-stream(question, topK)
    C->>S: ragAskStream(request)
    S-->>U: event:start
    S->>M: generateStream(context, chunkConsumer)
    M->>H: before(context)
    H->>R: retrieve(question, topK)
    R->>R: embed(question)
    R->>V: search(metaAlias, queryVector, topK)
    R->>V: search(clauseAlias, queryVector, topK)
    R->>R: merge/filter/buildContext/buildReferences
    R-->>H: RagRetrievalResult(context, references, hits)
    H-->>M: context.prompt = RAG Prompt
    M->>G: generateStream(prompt)
    loop 每个token/分片
        G-->>M: chunk
        M-->>S: chunkConsumer(chunk)
        S-->>U: event:delta
    end
    M-->>S: 返回最终context(含assistantMessage/references)
    S-->>U: event:references
    S-->>U: event:end
```

## 13.3 每一步做了什么（按代码执行顺序）

### Step 1：接收请求并进入 SSE 流

执行点：

```text
ChatController.ragAskStream
ChatServiceImpl.ragAskStream
```

说明：

1. 校验请求参数：`question` 必填，`topK` 可选且范围 1~20。
2. 创建 `SseEmitter(0L)`，表示超时由业务控制，不主动超时。
3. 先返回 `start` 事件，告诉前端“本轮问答已开始”。

---

### Step 2：进入统一 before/after 生命周期

执行点：

```text
ModelHookManager.generateStream
```

说明：

1. 先执行全部 `before` Hook（有序）。
2. 再调用模型流式生成。
3. 最后执行全部 `after` Hook（逆序）。

这一步保证了：

```text
普通问答 / 流式问答 / RAG问答
都走统一生命周期管线
```

---

### Step 3：RAG Hook 在 BEFORE_MODEL 阶段注入上下文

执行点：

```text
RagRetrievalModelHook.before
```

说明：

1. 判断是否开启本次 RAG（`context.ragEnabled == true`）。
2. 判断全局开关（`agent.rag.enabled`）。
3. 调用 `RagRetrievalService.retrieve(question, topK)` 执行检索。
4. 将结果写回上下文：
   - `ragContext`
   - `ragReferences`
   - `prompt`（替换为 RAG Prompt 模板）

---

### Step 4：检索服务执行 Two-Step RAG

执行点：

```text
RagRetrievalServiceImpl.retrieve
```

说明：

1. `normalizeTopK`：优先请求参数，兜底配置值，最大不超过 20。
2. `embed(question)`：把问题转成向量。
3. 并行逻辑上进行两类召回（实现上是顺序调用）：
   - 元数据索引别名：`standard_meta_current`
   - 条款索引别名：`standard_clause_current`
4. 合并命中结果并做：
   - 空值过滤
   - 相似度阈值过滤（`minScore` 可选）
   - 按分数降序
   - 按 `docId` 去重
5. 构建上下文 `context`（受 `maxContextChars` 控制）。
6. 构建可追溯引用 `references`（受 `referenceTextMaxChars` 控制）。

---

### Step 5：向量检索层执行相似度搜索

执行点：

```text
VectorIndexStore.search
```

具体实现：

1. Elasticsearch 环境：`ElasticsearchVectorIndexStore.search`
   - 调用 `POST /{index}/_search`
   - 用 `script_score + cosineSimilarity` 计算相似度
   - 解析 `_source` 为 `VectorSearchHit`
2. 内存环境：`InMemoryVectorIndexStore.search`
   - 遍历内存文档计算余弦相似度
   - 排序后返回 TopK（用于本地调试）

---

### Step 6：模型流式生成并逐片推送给前端

执行点：

```text
ModelGateway.generateStream
ChatServiceImpl.chunkConsumer
```

说明：

1. 模型每返回一个分片，服务端立即发出一个 `delta` 事件。
2. `ModelHookManager` 同时在内存中拼装完整回答，写入 `assistantMessage`。

---

### Step 7：流结束时返回 references 与 end

执行点：

```text
ChatServiceImpl.ragAskStream
```

说明：

1. 模型结束后，从 `resultContext` 取 `ragReferences`。
2. 推送 `references` 事件给前端渲染“答案依据”。
3. 推送 `end` 事件（包含 `referenceCount`）并 `emitter.complete()`。

---

### Step 8：异常处理

执行点：

```text
ChatServiceImpl.ragAskStream catch
```

说明：

1. 任意环节异常（检索失败、模型失败、SSE写失败）都会进入异常分支。
2. 服务端会尽力发送 `error` 事件，并在 `finally` 中关闭 SSE 连接。

## 13.4 配置参数如何影响代码流程

配置位置：

```yaml
agent:
  rag:
    enabled: true
    top-k: 5
    max-context-chars: 6000
    reference-text-max-chars: 300
    min-score:
```

参数影响点：

1. `enabled`：控制 `RagRetrievalModelHook` 是否执行检索增强。
2. `top-k`：请求不传 `topK` 时作为默认召回条数。
3. `max-context-chars`：限制注入 Prompt 的上下文长度。
4. `reference-text-max-chars`：限制引用文本返回长度。
5. `min-score`：过滤低分命中，减少噪声。

## 13.5 前端需要关注的事件语义

1. `start`：本轮已开始，前端可切换到“正在回答”状态。
2. `delta`：增量文本，前端做流式拼接渲染。
3. `references`：依据列表，前端可单独展示“引用条款”面板。
4. `end`：本轮完成，前端结束 loading。
5. `error`：本轮失败，前端提示错误并结束流。
