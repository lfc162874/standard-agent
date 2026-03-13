# Easy标准智能体 - 会话长期记忆接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调“会话与长期记忆”相关接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 统一响应结构：`ApiResponse<T>`
- 会话记忆策略：Redis 优先读取 + MySQL 持久化回源

后端当前实现的会话接口如下：

1. 新建会话
2. 获取会话列表
3. 获取会话详情
4. 在会话中发送消息

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/conversations
GET  http://localhost:38888/agent-backend/conversations
GET  http://localhost:38888/agent-backend/conversations/{id}
POST http://localhost:38888/agent-backend/conversations/{id}/chat
```

### 2.2 认证要求

本文件所有接口都需要登录认证，必须携带 `accessToken`。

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
  "timestamp": "2026-03-04T19:30:00.000+08:00"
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

## 3.1 新建会话

- 方法：`POST`
- 路径：`/agent-backend/conversations`
- 鉴权：需要（Bearer Token）

请求体（可选）：

```json
{
  "title": "质量体系讨论",
  "modelName": "qwen3.5-plus"
}
```

参数约束：

- `title`: 可选，最大长度 128
- `modelName`: 可选，最大长度 64

说明：

- 请求体可不传，后端会创建默认标题和默认模型的会话。

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "id": 1001,
    "title": "质量体系讨论",
    "modelName": "qwen3.5-plus",
    "createTime": "2026-03-04T19:30:00"
  },
  "timestamp": "2026-03-04T19:30:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/conversations' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "title": "质量体系讨论",
    "modelName": "qwen3.5-plus"
  }'
```

---

## 3.2 获取会话列表

- 方法：`GET`
- 路径：`/agent-backend/conversations`
- 鉴权：需要（Bearer Token）

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "id": 1001,
      "title": "质量体系讨论",
      "modelName": "qwen3.5-plus",
      "updateTime": "2026-03-04T19:32:10"
    },
    {
      "id": 1000,
      "title": "新会话",
      "modelName": "qwen3.5-plus",
      "updateTime": "2026-03-04T19:25:01"
    }
  ],
  "timestamp": "2026-03-04T19:32:12.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/conversations' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.3 获取会话详情

- 方法：`GET`
- 路径：`/agent-backend/conversations/{id}`
- 鉴权：需要（Bearer Token）

路径参数：

- `id`: 会话ID

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "id": 1001,
    "title": "质量体系讨论",
    "modelName": "qwen3.5-plus",
    "updateTime": "2026-03-04T19:32:10",
    "messages": [
      {
        "id": 9001,
        "role": "user",
        "content": "请解释IATF16949核心要求",
        "tokenCount": 18,
        "createTime": "2026-03-04T19:31:50"
      },
      {
        "id": 9002,
        "role": "assistant",
        "content": "核心包括过程方法、风险思维和汽车行业工具链。",
        "tokenCount": 28,
        "createTime": "2026-03-04T19:31:51"
      }
    ],
    "files": [
      {
        "fileId": 10001,
        "fileName": "IATF16949-条款解读.pdf",
        "fileType": "pdf",
        "fileSize": 524288,
        "parseStatus": 2,
        "parseStatusName": "解析成功",
        "bindSource": "AGENT_QUERY",
        "bindTime": "2026-03-11T10:15:20"
      }
    ]
  },
  "timestamp": "2026-03-04T19:32:12.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/conversations/1001' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.4 会话发送消息

- 方法：`POST`
- 路径：`/agent-backend/conversations/{id}/chat`
- 鉴权：需要（Bearer Token）

路径参数：

- `id`: 会话ID

请求体：

```json
{
  "message": "再展开讲讲APQP和PPAP。"
}
```

参数约束：

- `message`: 必填，非空白，最大长度 4000

说明：

- 后端会先读取该会话上下文记忆，再调用模型。
- 本轮 `user` 与 `assistant` 消息会自动写入长期记忆（MySQL）并刷新缓存（Redis）。

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "conversationId": 1001,
    "answer": "APQP是前期质量策划流程，PPAP是量产前批准流程，两者分别解决“如何策划”和“如何放行”。",
    "modelName": "qwen3.5-plus",
    "updateTime": "2026-03-04T19:35:20"
  },
  "timestamp": "2026-03-04T19:35:20.000+08:00"
}
```

失败响应示例（参数错误）：

```json
{
  "success": false,
  "code": "400",
  "message": "message message 不能为空",
  "data": null,
  "timestamp": "2026-03-04T19:35:20.000+08:00"
}
```

失败响应示例（会话不存在或无权限）：

```json
{
  "success": false,
  "code": "1000",
  "message": "会话不存在或无权限访问",
  "data": null,
  "timestamp": "2026-03-04T19:35:20.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/conversations/1001/chat' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "message": "再展开讲讲APQP和PPAP。"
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

- 收到 `401`：先走刷新 token；刷新失败跳转登录页。
- 收到 `1000`：直接展示后端 `message`（例如会话不存在）。
- 收到 `500`：统一提示“系统繁忙，请稍后重试”。

---

## 5. 前端 Axios 示例（可直接改造）

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend",
  timeout: 30000,
});

type ApiResponse<T> = {
  success: boolean;
  code: string;
  message: string;
  data: T;
  timestamp: string;
};

export type ConversationCreateRequest = {
  title?: string;
  modelName?: string;
};

export type ConversationCreateResponse = {
  id: number;
  title: string;
  modelName: string;
  createTime: string;
};

export type ConversationSummary = {
  id: number;
  title: string;
  modelName: string;
  updateTime: string;
};

export type ConversationMessage = {
  id: number;
  role: "user" | "assistant" | "system";
  content: string;
  tokenCount: number;
  createTime: string;
};

export type ConversationRelatedFile = {
  fileId: number;
  fileName: string;
  fileType: string;
  fileSize: number;
  parseStatus: number;
  parseStatusName: string;
  bindSource: string;
  bindTime: string;
};

export type ConversationDetail = {
  id: number;
  title: string;
  modelName: string;
  updateTime: string;
  messages: ConversationMessage[];
  files: ConversationRelatedFile[];
};

export type ConversationChatRequest = {
  message: string;
};

export type ConversationChatResponse = {
  conversationId: number;
  answer: string;
  modelName: string;
  updateTime: string;
};

export const conversationApi = {
  create: (accessToken: string, payload: ConversationCreateRequest = {}) =>
    http.post<ApiResponse<ConversationCreateResponse>>("/conversations", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  list: (accessToken: string) =>
    http.get<ApiResponse<ConversationSummary[]>>("/conversations", {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  detail: (accessToken: string, id: number) =>
    http.get<ApiResponse<ConversationDetail>>(`/conversations/${id}`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  chat: (accessToken: string, id: number, payload: ConversationChatRequest) =>
    http.post<ApiResponse<ConversationChatResponse>>(`/conversations/${id}/chat`, payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),
};
```

调用示例：

```ts
const createRes = await conversationApi.create(accessToken, {
  title: "质量体系讨论",
  modelName: "qwen3.5-plus",
});
const conversationId = createRes.data.data.id;

const chatRes = await conversationApi.chat(accessToken, conversationId, {
  message: "请解释IATF16949核心要求",
});
console.log(chatRes.data.data.answer);
```

---

## 6. 联调顺序建议

1. 调用登录接口获取 `accessToken`
2. 调用 `POST /conversations` 创建会话，保存 `conversationId`
3. 调用 `POST /conversations/{id}/chat` 发送消息
4. 调用 `GET /conversations/{id}` 回看历史消息，验证长期记忆
5. 调用 `GET /conversations` 验证会话列表排序与更新时间

如需完整登录流程，可参考登录认证接口文档：

- `docs/easy标准智能体登录认证接口文档.md`
