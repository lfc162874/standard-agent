# Easy标准智能体 - 向量数据维护接口文档（前端联调版）

## 1. 文档说明

本文件用于前端页面联调“向量数据维护模块”接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 统一响应结构：`ApiResponse<T>`
- 鉴权要求：需要登录，且仅 `ADMIN` 角色可操作
- 向量能力：支持全量重建、增量更新、索引版本管理、别名切换、单条重建、勾选批量重建
- 异步调度：任务提交后通过 Kafka 投递，消费者异步执行

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/vector/tasks/build
GET  http://localhost:38888/agent-backend/vector/tasks
GET  http://localhost:38888/agent-backend/vector/tasks/{taskNo}
GET  http://localhost:38888/agent-backend/vector/index-versions
POST http://localhost:38888/agent-backend/vector/index-versions/switch-alias
POST http://localhost:38888/agent-backend/vector/reindex-source
GET  http://localhost:38888/agent-backend/vector/meta/sources
POST http://localhost:38888/agent-backend/vector/meta/reindex-batch
```

### 2.2 通用请求头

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
  "timestamp": "2026-03-05T00:20:00.000+08:00"
}
```

---

## 3. 接口详情

## 3.1 启动向量构建任务

- 方法：`POST`
- 路径：`/agent-backend/vector/tasks/build`
- 鉴权：需要（管理员）

请求体：

```json
{
  "indexType": "META",
  "buildMode": "FULL",
  "autoSwitchAlias": true
}
```

参数说明：

- `indexType`：`META`（标准元数据）或 `CLAUSE`（标准条款）
- `buildMode`：`FULL`（全量重建）或 `INCREMENTAL`（增量更新）
- `autoSwitchAlias`：可选，是否构建完成后自动切换别名，默认 `true`

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "META_FULL_A1B2C3D4E5F6",
    "status": "PENDING",
    "targetIndexName": "standard_meta_index_v2",
    "submittedAt": "2026-03-05T00:20:00"
  },
  "timestamp": "2026-03-05T00:20:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/vector/tasks/build' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "indexType": "META",
    "buildMode": "FULL",
    "autoSwitchAlias": true
  }'
```

---

## 3.2 查询构建任务列表

- 方法：`GET`
- 路径：`/agent-backend/vector/tasks`
- 鉴权：需要（管理员）

查询参数：

- `indexType`：可选，`META` 或 `CLAUSE`

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "taskNo": "META_FULL_A1B2C3D4E5F6",
      "indexType": "META",
      "buildMode": "FULL",
      "targetIndexName": "standard_meta_index_v2",
      "status": "RUNNING",
      "totalCount": 1200,
      "successCount": 760,
      "failCount": 3,
      "progressPercent": 63,
      "startedAt": "2026-03-05T00:20:02",
      "finishedAt": null,
      "lastError": null,
      "createdAt": "2026-03-05T00:20:00"
    }
  ],
  "timestamp": "2026-03-05T00:21:10.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/vector/tasks?indexType=META' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.3 查询任务详情

- 方法：`GET`
- 路径：`/agent-backend/vector/tasks/{taskNo}`
- 鉴权：需要（管理员）

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "META_FULL_A1B2C3D4E5F6",
    "indexType": "META",
    "buildMode": "FULL",
    "targetIndexName": "standard_meta_index_v2",
    "status": "SUCCESS",
    "totalCount": 1200,
    "successCount": 1195,
    "failCount": 5,
    "progressPercent": 100,
    "startedAt": "2026-03-05T00:20:02",
    "finishedAt": "2026-03-05T00:23:30",
    "lastError": null,
    "createdAt": "2026-03-05T00:20:00"
  },
  "timestamp": "2026-03-05T00:23:31.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/vector/tasks/META_FULL_A1B2C3D4E5F6' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.4 查询索引版本列表

- 方法：`GET`
- 路径：`/agent-backend/vector/index-versions`
- 鉴权：需要（管理员）

查询参数：

- `indexType`：可选，`META` 或 `CLAUSE`

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "indexType": "META",
      "indexName": "standard_meta_index_v2",
      "aliasName": "standard_meta_current",
      "versionNo": 2,
      "status": "READY",
      "isCurrent": 1,
      "docCount": 25340,
      "switchedAt": "2026-03-05T00:24:00",
      "createdAt": "2026-03-05T00:20:00"
    },
    {
      "indexType": "META",
      "indexName": "standard_meta_index_v1",
      "aliasName": "standard_meta_current",
      "versionNo": 1,
      "status": "READY",
      "isCurrent": 0,
      "docCount": 24890,
      "switchedAt": "2026-03-04T22:00:00",
      "createdAt": "2026-03-04T21:40:00"
    }
  ],
  "timestamp": "2026-03-05T00:24:05.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/vector/index-versions?indexType=META' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.5 切换索引别名

- 方法：`POST`
- 路径：`/agent-backend/vector/index-versions/switch-alias`
- 鉴权：需要（管理员）

请求体：

```json
{
  "indexType": "META",
  "targetIndexName": "standard_meta_index_v2"
}
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "indexType": "META",
    "aliasName": "standard_meta_current",
    "currentIndexName": "standard_meta_index_v2",
    "switchedAt": "2026-03-05T00:24:00"
  },
  "timestamp": "2026-03-05T00:24:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/vector/index-versions/switch-alias' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "indexType": "META",
    "targetIndexName": "standard_meta_index_v2"
  }'
```

---

## 3.6 手工重建单条来源向量

- 方法：`POST`
- 路径：`/agent-backend/vector/reindex-source`
- 鉴权：需要（管理员）

请求体：

```json
{
  "indexType": "META",
  "sourceId": "GB_T_19001-2016"
}
```

说明：

- `META` 场景：`sourceId` 对应 `drms_standard_middle_sync.a001`
- `CLAUSE` 场景：`sourceId` 可传条款 `id` 或 `clause_no`

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": null,
  "timestamp": "2026-03-05T00:25:30.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/vector/reindex-source' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "indexType": "CLAUSE",
    "sourceId": "1024"
  }'
```

---

## 3.7 查询元数据勾选列表（分页）

- 方法：`GET`
- 路径：`/agent-backend/vector/meta/sources`
- 鉴权：需要（管理员）

查询参数：

- `pageNo`：可选，默认 `1`
- `pageSize`：可选，默认 `20`，最大 `100`
- `keyword`：可选，按 `a001/a100/a298` 模糊搜索

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "pageNo": 1,
    "pageSize": 20,
    "total": 2356,
    "records": [
      {
        "sourceId": "GB_T_19001-2016",
        "standardNo": "GB/T 19001-2016",
        "standardName": "质量管理体系 要求",
        "updateTime": "2026-03-05T10:20:30"
      }
    ]
  },
  "timestamp": "2026-03-05T10:30:01.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/vector/meta/sources?pageNo=1&pageSize=20&keyword=19001' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.8 按勾选ID批量重建元数据向量

- 方法：`POST`
- 路径：`/agent-backend/vector/meta/reindex-batch`
- 鉴权：需要（管理员）
- 执行方式：异步（提交后立即返回任务号）

请求体：

```json
{
  "sourceIds": [
    "GB_T_19001-2016",
    "GB_T_24001-2016",
    "GB_T_45001-2020"
  ]
}
```

说明：

- 单次最多支持 500 条 `sourceId`
- 若当前 `META` 别名尚未指向索引，后端会自动初始化一个 `META` 索引版本再写入
- 任务提交后请通过 `GET /agent-backend/vector/tasks/{taskNo}` 轮询进度与结果

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "META_SELECTIVE_A1B2C3D4E5F6",
    "status": "PENDING",
    "targetIndexName": "standard_meta_index_v1",
    "submittedAt": "2026-03-05T10:35:10"
  },
  "timestamp": "2026-03-05T10:35:10.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/vector/meta/reindex-batch' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "sourceIds": ["GB_T_19001-2016", "GB_T_24001-2016"]
  }'
```

任务进度查询示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/vector/tasks/META_SELECTIVE_A1B2C3D4E5F6' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4. 错误码与前端处理建议

错误码：

- `400`：参数校验失败
- `401`：未登录或 token 过期
- `403`：无权限（非管理员）
- `1000`：业务异常（如索引版本不存在、sourceId 不存在）
- `500`：系统异常（如 embedding/ES 调用失败）

前端建议：

1. `401`：走刷新 token，失败后跳登录。
2. `403`：提示“仅管理员可执行向量维护操作”。
3. `1000`：直接展示后端 `message`。
4. `500`：提示“系统繁忙，请稍后重试”。

---

## 5. Axios 调用示例

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend",
  timeout: 120000,
});

export type VectorBuildRequest = {
  indexType: "META" | "CLAUSE";
  buildMode: "FULL" | "INCREMENTAL";
  autoSwitchAlias?: boolean;
};

export type VectorMetaBatchReindexRequest = {
  sourceIds: string[];
};

export const vectorApi = {
  startBuild: (accessToken: string, payload: VectorBuildRequest) =>
    http.post("/vector/tasks/build", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  listTasks: (accessToken: string, indexType?: "META" | "CLAUSE") =>
    http.get("/vector/tasks", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params: { indexType },
    }),

  getTask: (accessToken: string, taskNo: string) =>
    http.get(`/vector/tasks/${taskNo}`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  listVersions: (accessToken: string, indexType?: "META" | "CLAUSE") =>
    http.get("/vector/index-versions", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params: { indexType },
    }),

  switchAlias: (accessToken: string, payload: { indexType: "META" | "CLAUSE"; targetIndexName: string }) =>
    http.post("/vector/index-versions/switch-alias", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  reindexSource: (accessToken: string, payload: { indexType: "META" | "CLAUSE"; sourceId: string }) =>
    http.post("/vector/reindex-source", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  listMetaSources: (
    accessToken: string,
    params?: { pageNo?: number; pageSize?: number; keyword?: string }
  ) =>
    http.get("/vector/meta/sources", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params,
    }),

  reindexMetaBatch: (accessToken: string, payload: VectorMetaBatchReindexRequest) =>
    http.post("/vector/meta/reindex-batch", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),
};
```
