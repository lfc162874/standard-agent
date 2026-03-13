# Easy标准智能体 - RAG检索增强接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调“RAG 检索增强 + 流式问答”接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 交互模式：`POST + SSE(text/event-stream)`
- 鉴权方式：`Bearer Token`

当前后端已实现 1 个 RAG 流式接口：

1. RAG 流式问答（检索增强）

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/chat/rag-ask-stream
```

### 2.2 认证要求

本接口默认受认证保护，必须携带登录后获取的 `accessToken`。

请求头示例：

```http
Content-Type: application/json
Accept: text/event-stream
Authorization: Bearer <accessToken>
```

### 2.3 接口行为说明

- 后端会在模型调用 `BEFORE_MODEL` 生命周期执行 RAG 检索。
- 检索命中来源包括标准元数据与标准条款向量索引。
- 返回流中会附带 `references` 事件，供前端展示“答案依据”。
- 当 `agent.rag.enabled=false` 时，接口仍会返回模型回答，但 `references` 可能为空。

---

## 3. 接口详情

## 3.1 RAG流式问答（SSE）

- 方法：`POST`
- 路径：`/agent-backend/chat/rag-ask-stream`
- 鉴权：需要（Bearer Token）
- 响应类型：`text/event-stream`

请求体：

```json
{
  "question": "GB/T 12345 对电机效率有什么要求？",
  "topK": 5,
  "conversationId": 1001
}
```

参数约束：

- `question`: 必填，非空白，最大长度 4000
- `topK`: 可选，范围 1~20；不传则使用后端配置默认值（`agent.rag.top-k`）
- `conversationId`: 可选，会话ID（大于0）。传入后启用“长期记忆 + RAG”融合。

---

## 4. SSE事件协议

事件顺序（正常场景）：

1. `start`
2. `delta`（多次）
3. `references`（可选，仅当后端配置启用并有可返回引用）
4. `end`

异常场景：

1. `start`（可能）
2. `error`

### 4.1 start

含义：本次流式问答开始。

示例：

```text
event:start
data:{"question":"GB/T 12345 对电机效率有什么要求？","topK":5}
```

### 4.2 delta

含义：模型输出增量分片。

示例：

```text
event:delta
data:{"content":"根据检索到的标准条款，电机效率应不低于..."}
```

### 4.3 references

含义：可追溯引用信息（RAG 检索结果摘要）。

示例：

```text
event:references
data:{"references":[{"standard":"GB/T 12345","clause":"5.2","text":"电机效率不得低于90%...","sourceType":"CLAUSE","sourceId":"10501","score":1.7823}]}
```

字段说明：

- `standard`: 标准编号/名称
- `clause`: 条款编号（元数据命中时可能为空）
- `text`: 命中片段摘要
- `sourceType`: 来源类型（`META` / `CLAUSE`）
- `sourceId`: 来源业务ID
- `score`: 相似度分数

### 4.4 end

含义：本次流式输出结束。

示例：

```text
event:end
data:{"done":true,"referenceCount":1}
```

### 4.5 error

含义：流式处理失败。

示例：

```text
event:error
data:{"message":"模型流式调用失败"}
```

---

## 5. curl调用示例

> 注意：`-N` 用于关闭缓冲，实时显示 SSE 事件。

```bash
curl -N -X POST 'http://localhost:38888/agent-backend/chat/rag-ask-stream' \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "question": "GB/T 12345 对电机效率有什么要求？",
    "topK": 5
  }'
```

---

## 6. Axios调用示例

### 6.1 Axios（Node/Electron 场景）

```ts
import axios from "axios";

async function ragAskStreamByAxios(accessToken: string) {
  const response = await axios.post(
    "http://localhost:38888/agent-backend/chat/rag-ask-stream",
    {
      question: "GB/T 12345 对电机效率有什么要求？",
      topK: 5,
    },
    {
      responseType: "stream",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: "text/event-stream",
      },
      timeout: 0,
    }
  );

  response.data.on("data", (chunk: Buffer) => {
    const text = chunk.toString("utf-8");
    console.log(text);
  });

  response.data.on("end", () => {
    console.log("stream done");
  });
}
```

### 6.2 浏览器推荐（Fetch + ReadableStream）

```ts
async function ragAskStreamByFetch(accessToken: string) {
  const resp = await fetch("http://localhost:38888/agent-backend/chat/rag-ask-stream", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "text/event-stream",
      Authorization: `Bearer ${accessToken}`,
    },
    body: JSON.stringify({
      question: "GB/T 12345 对电机效率有什么要求？",
      topK: 5,
    }),
  });

  if (!resp.ok || !resp.body) {
    throw new Error("SSE 请求失败");
  }

  const reader = resp.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";

  while (true) {
    const { done, value } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });

    // 按 SSE 空行分帧（\n\n）
    const frames = buffer.split("\n\n");
    buffer = frames.pop() ?? "";

    for (const frame of frames) {
      if (!frame.trim()) continue;
      const lines = frame.split("\n");
      const event = lines.find((line) => line.startsWith("event:"))?.slice(6).trim();
      const dataLine = lines.find((line) => line.startsWith("data:"))?.slice(5).trim();
      const data = dataLine ? JSON.parse(dataLine) : {};
      console.log("SSE Event:", event, data);
    }
  }
}
```

---

## 7. 错误码与前端处理建议

常见错误码：

- `400`: 请求参数不合法（如 `question` 为空、`topK` 越界）
- `401`: 未认证或认证失效
- `403`: 无访问权限
- `1000`: 业务处理失败（如模型调用异常、向量检索异常）
- `500`: 系统异常

前端处理建议：

- `401`：优先执行刷新 token，失败后跳转登录页。
- `403`：提示当前账号无访问权限。
- 收到 `event:error`：立即停止本次流显示并提示 `message`。
- `references` 事件可单独渲染为“依据条款”区域，增强答案可解释性。
