# Easy标准智能体 - 智能问答接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调“基础智能问答”接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 当前问答模型：`qwen3.5-plus`（后端通过 DashScope SDK `MultiModalConversation.call` 接入）
- 统一响应结构：`ApiResponse<T>`

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/chat/ask
POST http://localhost:38888/agent-backend/chat/ask-stream
```

### 2.2 认证要求

该接口默认受认证保护，必须携带登录后获取的 `accessToken`。

请求头示例：

```http
Content-Type: application/json
Authorization: Bearer <accessToken>
```

### 2.3 统一响应结构

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {},
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

字段说明：

- `success`: 是否成功
- `code`: 业务码（成功固定为 `0`）
- `message`: 业务信息
- `data`: 业务数据
- `timestamp`: 服务端响应时间

---

## 3. 接口详情

## 3.1 基础智能问答

- 方法：`POST`
- 路径：`/agent-backend/chat/ask`
- 鉴权：需要（Bearer Token）

请求体：

```json
{
  "question": "ISO9001和IATF16949有什么区别？"
}
```

参数约束：

- `question`: 必填，非空白，最大长度 4000

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "question": "ISO9001和IATF16949有什么区别？",
    "answer": "IATF16949基于ISO9001并增加了汽车行业特定要求，例如APQP、PPAP、FMEA等。"
  },
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

失败响应示例（参数错误）：

```json
{
  "success": false,
  "code": "400",
  "message": "question question 不能为空",
  "data": null,
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

失败响应示例（未登录/Token失效）：

```json
{
  "success": false,
  "code": "401",
  "message": "未认证或认证已失效",
  "data": null,
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/chat/ask' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "question": "ISO9001和IATF16949有什么区别？"
  }'
```

## 3.2 流式智能问答（SSE）

- 方法：`POST`
- 路径：`/agent-backend/chat/ask-stream`
- 鉴权：需要（Bearer Token）
- 响应类型：`text/event-stream`

请求体：

```json
{
  "question": "请分三点解释IATF16949的核心要求。"
}
```

参数约束：

- `question`: 必填，非空白，最大长度 4000

SSE 事件说明：

- `start`: 流开始，携带本次问题
- `delta`: 模型增量内容分片
- `end`: 流结束
- `error`: 流式处理异常

示例事件流（简化）：

```text
event:start
data:{"question":"请分三点解释IATF16949的核心要求。"}

event:delta
data:{"content":"第一点：过程方法与风险思维。"}

event:delta
data:{"content":"第二点：产品实现全流程控制（APQP/PPAP/FMEA/MSA/SPC）。"}

event:end
data:{"done":true}
```

curl 示例（`-N` 关闭缓冲，实时看流）：

```bash
curl -N -X POST 'http://localhost:38888/agent-backend/chat/ask-stream' \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "question": "请分三点解释IATF16949的核心要求。"
  }'
```

---

## 4. 错误码与前端处理建议

错误码说明：

- `400`: 请求参数错误
- `401`: 未认证或认证已失效
- `403`: 无访问权限
- `1000`: 业务处理失败
- `500`: 系统异常

前端处理建议：

- 收到 `401`：先尝试刷新 token，刷新失败则跳转登录页。
- 收到 `403`：提示无权限。
- 收到 `400` 或 `1000`：直接展示 `message` 给用户。
- 收到 `500`：统一提示“系统繁忙，请稍后重试”。

---

## 5. 前端 Axios 示例（可直接改造）

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend",
  timeout: 30000,
});

export type AskRequest = {
  question: string;
};

export type AskResponse = {
  question: string;
  answer: string;
};

export const chatApi = {
  ask: (accessToken: string, payload: AskRequest) =>
    http.post<{
      success: boolean;
      code: string;
      message: string;
      data: AskResponse;
      timestamp: string;
    }>("/chat/ask", payload, {
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    }),
};
```

调用示例：

```ts
const res = await chatApi.ask(accessToken, {
  question: "ISO9001和IATF16949有什么区别？",
});

if (res.data.success) {
  console.log(res.data.data.answer);
}
```

### 5.1 流式问答前端示例（Fetch SSE）

浏览器端 `POST + SSE` 推荐使用 `fetch` 读取 `ReadableStream`：

```ts
export async function askStream(
  accessToken: string,
  payload: { question: string },
  onDelta: (chunk: string) => void
) {
  const resp = await fetch("http://localhost:38888/agent-backend/chat/ask-stream", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Accept": "text/event-stream",
      "Authorization": `Bearer ${accessToken}`,
    },
    body: JSON.stringify(payload),
  });

  if (!resp.ok || !resp.body) {
    throw new Error(`stream request failed: ${resp.status}`);
  }

  const reader = resp.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;

    buffer += decoder.decode(value, { stream: true });
    const events = buffer.split("\n\n");
    buffer = events.pop() ?? "";

    for (const rawEvent of events) {
      const lines = rawEvent.split("\n");
      const eventLine = lines.find((line) => line.startsWith("event:"));
      const dataLine = lines.find((line) => line.startsWith("data:"));
      if (!eventLine || !dataLine) continue;

      const eventName = eventLine.slice(6).trim();
      const dataText = dataLine.slice(5).trim();
      const data = JSON.parse(dataText);

      if (eventName === "delta" && data.content) {
        onDelta(data.content);
      }
      if (eventName === "end") {
        return;
      }
      if (eventName === "error") {
        throw new Error(data.message || "stream error");
      }
    }
  }
}
```

---

## 6. 联调顺序建议

1. 先调用登录接口获取 `accessToken`
2. 先用 `/chat/ask` 验证普通问答可用
3. 再联调 `/chat/ask-stream` 做流式渲染
4. 若返回 `401`，走刷新令牌流程后重试问答接口

如需完整登录流程，可参考登录认证接口文档：

- `docs/easy标准智能体登录认证接口文档.md`
