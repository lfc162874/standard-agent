# Easy标准智能体 - 多PDF Agent流式接口文档（前端联调版）

## 1. 文档说明

本文件用于前端联调多PDF Agent + Tool Calling 流式问答能力。

- 统一前缀：`/agent-backend`
- 服务端口：`38888`
- 协议：`SSE (text/event-stream)`
- 鉴权：`Bearer Token`

---

## 2. 接口总览

### 2.1 Agent 流式问答

- 方法：`POST`
- 路径：`/agent-backend/agent/query-stream`
- 响应：`text/event-stream`

完整 URL 示例：

```text
http://localhost:38888/agent-backend/agent/query-stream
```

---

## 3. 请求参数

请求体示例：

```json
{
  "question": "请对比文件A和文件B在不合格品控制上的差异",
  "mode": "AUTO",
  "fileIds": [101, 102],
  "conversationId": 1001,
  "topK": 8
}
```

字段说明：

- `question`：必填，问题文本，最大 4000 字符。
- `mode`：可选，`AUTO/LOOKUP/QA/SUMMARY/COMPARE`。
  - `AUTO`：后端规则优先，规则未命中再走 LLM 分类。
- `fileIds`：可选，限定文件范围。
  - 不传时后端自动筛选当前用户可用文件。
- `conversationId`：可选，会话ID。
  - 传入后会走会话记忆生命周期（before/after）。
- `topK`：可选，默认 8，最大 20。

---

## 4. SSE 事件协议

正常顺序：

1. `start`
2. `intent`
3. `tool_trace`（多次）
4. `delta`（多次）
5. `references`
6. `end`

异常顺序：

1. `start`（可能）
2. `error`

### 4.1 start

```text
event:start
data:{"question":"...","mode":"AUTO","topK":8,"conversationId":1001,"requestedFileIds":[101,102]}
```

### 4.2 intent

```text
event:intent
data:{"intent":"COMPARE","source":"RULE","reason":"命中规则关键词"}
```

### 4.3 tool_trace

```text
event:tool_trace
data:{"trace":{"tool":"file_vector_retrieve","status":"DEGRADED","durationMs":241,"request":{"topK":8,"fileIds":[101,102]},"result":{"vectorHitCount":0,"fallbackKeywordHitCount":3},"degradeReason":"向量召回为空，已回退关键词检索","errorMessage":null,"executedAt":"2026-03-10T15:12:01"}}
```

字段说明：

- `tool`：工具名（`file_search/file_content_lookup/file_vector_retrieve/file_metadata_get/context_assembly`）
- `status`：`SUCCESS/DEGRADED/FAILED/TIMEOUT`
- `durationMs`：耗时
- `request`：入参摘要（脱敏）
- `result`：结果摘要
- `degradeReason`：降级原因
- `errorMessage`：错误信息（脱敏）

### 4.4 delta

```text
event:delta
data:{"content":"根据提供的文件证据，A在..."}
```

### 4.5 references

```text
event:references
data:{"references":[{"fileId":101,"fileName":"A.pdf","pageNo":12,"chunkId":"FILE_101_35","score":1.7342,"content":"..."}]}
```

说明：`references` 表示证据片段，不代表法规级“权威条款引用”。

### 4.6 end

```text
event:end
data:{"done":true,"referenceCount":5,"toolTraceCount":4}
```

### 4.7 error

```text
event:error
data:{"message":"Agent 流式问答失败"}
```

---

## 5. cURL 示例

```bash
curl -N -X POST 'http://localhost:38888/agent-backend/agent/query-stream' \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "question": "总结这两份文件的关键要求",
    "mode": "SUMMARY",
    "fileIds": [101,102],
    "conversationId": 1001,
    "topK": 8
  }'
```

---

## 6. Axios / Fetch 示例

### 6.1 Axios（Node/Electron）

```ts
import axios from "axios";

async function queryAgentStream(accessToken: string) {
  const response = await axios.post(
    "http://localhost:38888/agent-backend/agent/query-stream",
    {
      question: "请对比A和B的要求差异",
      mode: "AUTO",
      fileIds: [101, 102],
      topK: 8,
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
    console.log(chunk.toString("utf-8"));
  });
}
```

### 6.2 浏览器（Fetch + ReadableStream）

```ts
async function queryAgentByFetch(accessToken: string) {
  const resp = await fetch("http://localhost:38888/agent-backend/agent/query-stream", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "text/event-stream",
      Authorization: `Bearer ${accessToken}`,
    },
    body: JSON.stringify({
      question: "请总结这份文档",
      mode: "AUTO",
      topK: 8,
    }),
  });

  if (!resp.ok || !resp.body) {
    throw new Error("请求失败");
  }

  const reader = resp.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    const frames = buffer.split("\n\n");
    buffer = frames.pop() ?? "";

    for (const frame of frames) {
      const lines = frame.split("\n");
      const event = lines.find((v) => v.startsWith("event:"))?.slice(6).trim();
      const dataText = lines.find((v) => v.startsWith("data:"))?.slice(5).trim();
      const data = dataText ? JSON.parse(dataText) : {};
      console.log(event, data);
    }
  }
}
```
