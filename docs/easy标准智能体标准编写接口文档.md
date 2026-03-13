# Easy标准智能体 - 标准编写接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调“标准编写（Multi-Agent + Spring AI Alibaba Graph）”模块接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 统一响应结构：`ApiResponse<T>`
- 鉴权方式：`Authorization: Bearer <accessToken>`
- 执行模式：异步任务（Kafka 入队执行），前端通过“任务详情 + SSE进度流”观察状态

当前后端已开放接口：

1. 创建标准编写任务
2. 查询任务详情
3. 查询章节列表
4. 查询章节详情
5. 手动触发导出 Word
6. 查询导出结果
7. 订阅任务进度流（SSE）
8. 取消任务
9. 查询智能体运行轨迹

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/standard-authoring/tasks
GET  http://localhost:38888/agent-backend/standard-authoring/tasks/{taskNo}/stream
```

### 2.2 通用请求头

除 SSE 外：

```http
Content-Type: application/json
Authorization: Bearer <accessToken>
```

SSE：

```http
Accept: text/event-stream
Authorization: Bearer <accessToken>
```

### 2.3 统一响应结构

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {},
  "timestamp": "2026-03-12T10:30:00.000+08:00"
}
```

字段说明：

- `success`: 是否成功
- `code`: 业务码（成功固定为 `0`）
- `message`: 业务信息
- `data`: 业务数据
- `timestamp`: 服务端响应时间

---

## 3. 状态字段约定

### 3.1 任务状态 `status`

- `PENDING`: 已创建，等待调度
- `PLANNING`: 规划阶段（PlanAgent）
- `WRITING`: 章节并行写作阶段（Section Agents）
- `REVIEWING`: 校对阶段（ReviewAgent）
- `COMPOSING`: 编排阶段（ComposeAgent）
- `EXPORTING`: 导出阶段（ExportAgent）
- `SUCCESS`: 全流程完成
- `FAILED`: 执行失败
- `CANCELED`: 已取消

### 3.2 章节状态 `section.status`

- `PENDING`
- `RUNNING`
- `SUCCESS`
- `FAILED`

### 3.3 导出状态 `export.status`

- `PENDING`
- `RUNNING`
- `SUCCESS`
- `FAILED`

---

## 4. 接口详情

## 4.1 创建标准编写任务

- 方法：`POST`
- 路径：`/agent-backend/standard-authoring/tasks`
- 鉴权：需要

请求体示例：

```json
{
  "topic": "电动汽车充电设备能效标准",
  "industry": "新能源汽车",
  "standardType": "推荐性国家标准",
  "conversationId": 1001,
  "fileIds": [201, 202, 203],
  "mode": "AUTO",
  "autoExportWord": true
}
```

参数约束：

- `topic`: 必填，最大 255
- `industry`: 必填，最大 128
- `standardType`: 必填，最大 64
- `conversationId`: 可选，会话ID（用于会话上下文关联）
- `fileIds`: 可选，文件ID列表
  - 必须属于当前用户
  - 必须已解析成功（`parse_status=SUCCESS`）
- `mode`: 可选，`AUTO` 或 `MANUAL`（不传默认 `AUTO`）
- `autoExportWord`: 可选，是否自动导出（不传默认 `true`）

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "status": "PENDING",
    "progressPercent": 0,
    "createdAt": "2026-03-12T10:35:12"
  },
  "timestamp": "2026-03-12T10:35:12.115+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/standard-authoring/tasks' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "topic": "电动汽车充电设备能效标准",
    "industry": "新能源汽车",
    "standardType": "推荐性国家标准",
    "conversationId": 1001,
    "fileIds": [201, 202, 203],
    "mode": "AUTO",
    "autoExportWord": true
  }'
```

---

## 4.2 查询任务详情

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}`
- 鉴权：需要

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "topic": "电动汽车充电设备能效标准",
    "industry": "新能源汽车",
    "standardType": "推荐性国家标准",
    "mode": "AUTO",
    "status": "WRITING",
    "currentNode": "SectionParallelAgent",
    "progressPercent": 37,
    "errorMessage": null,
    "startedAt": "2026-03-12T10:35:15",
    "finishedAt": null,
    "createdAt": "2026-03-12T10:35:12",
    "updatedAt": "2026-03-12T10:35:46"
  },
  "timestamp": "2026-03-12T10:35:46.001+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.3 查询章节列表

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/sections`
- 鉴权：需要

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "sectionNo": "1",
      "sectionTitle": "范围",
      "status": "SUCCESS",
      "wordCount": 268,
      "updatedAt": "2026-03-12T10:36:02"
    },
    {
      "sectionNo": "4",
      "sectionTitle": "技术要求",
      "status": "RUNNING",
      "wordCount": 0,
      "updatedAt": "2026-03-12T10:36:04"
    }
  ],
  "timestamp": "2026-03-12T10:36:04.220+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/sections' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.4 查询章节详情

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/sections/{sectionNo}`
- 鉴权：需要

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "sectionNo": "4",
    "sectionTitle": "技术要求",
    "status": "SUCCESS",
    "contentMd": "4 技术要求\n\n4.1 总则 ...",
    "references": [
      {
        "refType": "FILE",
        "refSource": "agent_file",
        "refId": "201",
        "refName": "充电设备技术规范.pdf",
        "refUri": "oss://bucket/path/file.pdf",
        "quoteText": "设备在额定工况下转换效率不低于95%。",
        "score": 1.7234,
        "pageNo": 12,
        "chunkId": "FILE_201_034"
      }
    ],
    "updatedAt": "2026-03-12T10:36:32"
  },
  "timestamp": "2026-03-12T10:36:32.888+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/sections/4' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.5 手动触发导出 Word

- 方法：`POST`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/export-word`
- 鉴权：需要

说明：

- 仅当任务已有 `composedDocument` 才能触发导出；
- 导出为异步执行，会投递导出消息；
- 返回的是当前导出记录快照。

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "fileName": "电动汽车充电设备能效标准.docx",
    "ossUrl": null,
    "fileSize": 0,
    "status": "PENDING",
    "errorMessage": null,
    "updatedAt": "2026-03-12T10:37:10"
  },
  "timestamp": "2026-03-12T10:37:10.155+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/export-word' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.6 查询导出结果

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/export`
- 鉴权：需要

成功响应示例（已成功）：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "fileName": "电动汽车充电设备能效标准.docx",
    "ossUrl": "https://your-bucket.oss-cn-xxx.aliyuncs.com/standard/generated/2026/03/STD_AUTH_93A1B2CD/电动汽车充电设备能效标准.docx",
    "fileSize": 185237,
    "status": "SUCCESS",
    "errorMessage": null,
    "updatedAt": "2026-03-12T10:37:49"
  },
  "timestamp": "2026-03-12T10:37:49.519+08:00"
}
```

成功响应示例（尚未生成导出记录）：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "fileName": null,
    "ossUrl": null,
    "fileSize": 0,
    "status": "PENDING",
    "errorMessage": null,
    "updatedAt": null
  },
  "timestamp": "2026-03-12T10:37:22.410+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/export' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.7 订阅任务进度流（SSE）

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/stream`
- 鉴权：需要
- 响应类型：`text/event-stream`

SSE 事件顺序（正常）：

1. `start`
2. `progress`（多次）
3. `section`（多次）
4. `agent_trace`（多次）
5. `end`

异常事件：

- `error`

示例事件流（简化）：

```text
event:start
data:{"taskNo":"STD_AUTH_93A1B2CD","message":"标准编写任务进度订阅已建立"}

event:progress
data:{"taskNo":"STD_AUTH_93A1B2CD","status":"PLANNING","currentNode":"PlanAgent","progressPercent":5,"errorMessage":null,"updatedAt":"2026-03-12T10:35:15","finishedAt":null}

event:section
data:{"taskNo":"STD_AUTH_93A1B2CD","total":8,"success":2,"running":3,"failed":0,"pending":3}

event:agent_trace
data:{"trace":{"id":12,"taskNo":"STD_AUTH_93A1B2CD","agentKey":"plan_agent","agentName":"PlanAgent","agentType":"GRAPH_NODE","sectionNo":null,"sectionTitle":null,"status":"SUCCESS","inputSummary":"topic=电动汽车充电设备能效标准, industry=新能源汽车, standardType=推荐性国家标准","outputSummary":"规划摘要长度=326","thinkingJson":"{\"stage\":\"PLAN\",\"objective\":\"生成标准编写总体规划摘要\",\"inputs\":\"topic=...\",\"strategy\":\"读取 PLAN/COMMON 规则并生成可执行边界\",\"decision\":\"先给出编写边界，再约束章节结构\",\"resultPreview\":\"...\"}","errorMessage":null,"startedAt":"2026-03-12T10:35:15","finishedAt":"2026-03-12T10:35:17","durationMs":2011,"updatedAt":"2026-03-12T10:35:17"}}

event:end
data:{"taskNo":"STD_AUTH_93A1B2CD","status":"SUCCESS","done":true}
```

curl 示例（`-N` 关闭缓冲）：

```bash
curl -N -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/stream' \
  -H 'Accept: text/event-stream' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.8 取消任务

- 方法：`POST`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/cancel`
- 鉴权：需要

说明：

- 若任务已在终态（`SUCCESS/FAILED/CANCELED`），接口幂等返回；
- `canceled=true` 表示已取消成功或任务本身已是取消态。

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_93A1B2CD",
    "canceled": true
  },
  "timestamp": "2026-03-12T10:38:13.446+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/cancel' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.9 查询智能体运行轨迹

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/agent-traces`
- 鉴权：需要

说明：

- 返回该任务已落库的完整智能体轨迹；
- 建议用于页面初始化回放，避免仅依赖 SSE 导致刷新后丢失历史轨迹。

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "id": 12,
      "taskNo": "STD_AUTH_93A1B2CD",
      "agentKey": "plan_agent",
      "agentName": "PlanAgent",
      "agentType": "GRAPH_NODE",
      "sectionNo": null,
      "sectionTitle": null,
      "status": "SUCCESS",
      "inputSummary": "topic=电动汽车充电设备能效标准, industry=新能源汽车, standardType=推荐性国家标准",
      "outputSummary": "规划摘要长度=326",
      "thinkingJson": "{\"stage\":\"PLAN\",\"objective\":\"生成标准编写总体规划摘要\",\"inputs\":\"topic=...\"}",
      "errorMessage": null,
      "startedAt": "2026-03-12T10:35:15",
      "finishedAt": "2026-03-12T10:35:17",
      "durationMs": 2011,
      "updatedAt": "2026-03-12T10:35:17"
    }
  ],
  "timestamp": "2026-03-12T10:39:30.103+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/standard-authoring/tasks/STD_AUTH_93A1B2CD/agent-traces' \
  -H 'Authorization: Bearer <accessToken>'
```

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

export type CreateStandardTaskReq = {
  topic: string;
  industry: string;
  standardType: string;
  conversationId?: number;
  fileIds?: number[];
  mode?: "AUTO" | "MANUAL";
  autoExportWord?: boolean;
};

export const standardAuthorApi = {
  createTask: (token: string, payload: CreateStandardTaskReq) =>
    http.post<ApiResponse<{
      taskNo: string;
      status: string;
      progressPercent: number;
      createdAt: string;
    }>>("/standard-authoring/tasks", payload, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  getTask: (token: string, taskNo: string) =>
    http.get<ApiResponse<{
      taskNo: string;
      topic: string;
      industry: string;
      standardType: string;
      mode: string;
      status: string;
      currentNode: string;
      progressPercent: number;
      errorMessage: string | null;
      startedAt: string | null;
      finishedAt: string | null;
      createdAt: string;
      updatedAt: string;
    }>>(`/standard-authoring/tasks/${taskNo}`, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  listSections: (token: string, taskNo: string) =>
    http.get<ApiResponse<Array<{
      sectionNo: string;
      sectionTitle: string;
      status: string;
      wordCount: number;
      updatedAt: string;
    }>>>(`/standard-authoring/tasks/${taskNo}/sections`, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  getSectionDetail: (token: string, taskNo: string, sectionNo: string) =>
    http.get<ApiResponse<{
      taskNo: string;
      sectionNo: string;
      sectionTitle: string;
      status: string;
      contentMd: string;
      references: Array<{
        refType: string;
        refSource: string;
        refId: string;
        refName: string;
        refUri: string;
        quoteText: string;
        score: number;
        pageNo: number | null;
        chunkId: string | null;
      }>;
      updatedAt: string;
    }>>(`/standard-authoring/tasks/${taskNo}/sections/${sectionNo}`, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  triggerExport: (token: string, taskNo: string) =>
    http.post<ApiResponse<{
      taskNo: string;
      fileName: string | null;
      ossUrl: string | null;
      fileSize: number;
      status: string;
      errorMessage: string | null;
      updatedAt: string | null;
    }>>(`/standard-authoring/tasks/${taskNo}/export-word`, null, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  getExport: (token: string, taskNo: string) =>
    http.get<ApiResponse<{
      taskNo: string;
      fileName: string | null;
      ossUrl: string | null;
      fileSize: number;
      status: string;
      errorMessage: string | null;
      updatedAt: string | null;
    }>>(`/standard-authoring/tasks/${taskNo}/export`, {
      headers: { Authorization: `Bearer ${token}` },
    }),

  cancelTask: (token: string, taskNo: string) =>
    http.post<ApiResponse<{ taskNo: string; canceled: boolean }>>(
      `/standard-authoring/tasks/${taskNo}/cancel`,
      null,
      { headers: { Authorization: `Bearer ${token}` } }
    ),

  listAgentTraces: (token: string, taskNo: string) =>
    http.get<ApiResponse<Array<{
      id: number;
      taskNo: string;
      agentKey: string;
      agentName: string;
      agentType: string;
      sectionNo: string | null;
      sectionTitle: string | null;
      status: "RUNNING" | "SUCCESS" | "FAILED";
      inputSummary: string | null;
      outputSummary: string | null;
      thinkingJson: string | null;
      errorMessage: string | null;
      startedAt: string | null;
      finishedAt: string | null;
      durationMs: number | null;
      updatedAt: string | null;
    }>>>(`/standard-authoring/tasks/${taskNo}/agent-traces`, {
      headers: { Authorization: `Bearer ${token}` },
    }),
};
```

### 5.1 SSE 进度流（浏览器 Fetch）

```ts
export async function subscribeStandardTaskStream(token: string, taskNo: string) {
  const resp = await fetch(
    `http://localhost:38888/agent-backend/standard-authoring/tasks/${taskNo}/stream`,
    {
      method: "GET",
      headers: {
        Accept: "text/event-stream",
        Authorization: `Bearer ${token}`,
      },
    }
  );

  if (!resp.ok || !resp.body) {
    throw new Error(`SSE连接失败: ${resp.status}`);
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

      if (event === "progress") {
        // 刷新任务级进度
        console.log("task progress", data);
      } else if (event === "section") {
        // 刷新章节聚合进度
        console.log("section progress", data);
      } else if (event === "agent_trace") {
        // 刷新智能体运行轨迹面板（时间线）
        console.log("agent trace", data.trace);
      } else if (event === "end") {
        console.log("task done", data);
      } else if (event === "error") {
        console.error("task stream error", data);
      }
    }
  }
}
```

---

## 6. 错误码与联调建议

常见错误码：

- `400`: 参数错误（如 `taskNo`/`sectionNo` 为空）
- `401`: 未认证或 Token 失效
- `403`: 无权限访问
- `1000`: 业务错误（如文件无权限、文件未解析成功、任务不存在等）
- `500`: 系统异常

前端建议：

1. 创建任务后，先调一次任务详情，再建立 SSE 订阅，避免错过初始状态。
2. 导出建议轮询 `/export`（2~3秒一次），直到 `SUCCESS/FAILED`。
3. 收到 `401` 时先尝试刷新 Token，刷新失败再跳登录页。
4. 收到 `1000` 时直接展示 `message`，便于业务排障。
