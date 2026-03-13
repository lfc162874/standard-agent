# Easy标准智能体 - 文件解析接口文档（前端联调版）

## 1. 文档说明

本文件用于前端页面联调“文件解析模块”接口。

- 统一接口前缀：`/agent-backend`
- 当前后端端口：`38888`
- 统一响应结构：`ApiResponse<T>`
- 鉴权要求：需要登录（Bearer Token）
- 解析机制：先上传到存储，再由前端调用“开始解析”接口触发异步 Kafka 任务

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/file/upload
POST http://localhost:38888/agent-backend/file/{fileId}/parse/start
GET  http://localhost:38888/agent-backend/file/page
GET  http://localhost:38888/agent-backend/file/{fileId}
PUT  http://localhost:38888/agent-backend/file/{fileId}/name
DELETE http://localhost:38888/agent-backend/file/{fileId}
POST http://localhost:38888/agent-backend/file/batch-delete
GET  http://localhost:38888/agent-backend/file/{fileId}/metadata
GET  http://localhost:38888/agent-backend/file/{fileId}/contents
POST http://localhost:38888/agent-backend/file/{fileId}/parse/retry
```

### 2.2 通用请求头

```http
Authorization: Bearer <accessToken>
```

说明：

1. `upload` 为 `multipart/form-data`，不要手动设置 `Content-Type`。
2. 其他接口可使用 `application/json`。

### 2.3 统一响应结构

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {},
  "timestamp": "2026-03-06T16:30:00.000+08:00"
}
```

---

## 3. 数据结构说明

### 3.1 解析状态 `parseStatus`

1. `0`：未解析（仅上传完成，尚未触发解析）
2. `1`：解析中
3. `2`：解析成功
4. `3`：解析失败

### 3.2 文件上传返回 `FileUploadVo`

```json
{
  "fileId": 12,
  "fileName": "GB-T-19001.pdf",
  "fileType": "PDF",
  "fileSize": 638227,
  "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
  "parseStatus": 0,
  "parseTaskNo": "FILE_INIT_5D2C978C8C50",
  "uploadTime": "2026-03-06T16:30:00"
}
```

### 3.3 向量状态 `vectorStatus`

1. `PENDING`：待构建
2. `BUILDING`：构建中
3. `READY`：构建成功
4. `EMPTY`：无可构建向量
5. `FAILED`：构建失败

---

## 4. 接口详情

## 4.1 上传文件（仅上传，不解析）

- 方法：`POST`
- 路径：`/agent-backend/file/upload`
- 鉴权：需要登录
- 请求类型：`multipart/form-data`

请求参数：

1. `file`：必填，支持 `pdf/jpg/jpeg/png`，默认最大 50MB
2. 上传成功后不会自动解析，需调用“开始解析”接口

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "fileName": "GB-T-19001.pdf",
    "fileType": "PDF",
    "fileSize": 638227,
    "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
    "parseStatus": 0,
    "parseTaskNo": "FILE_INIT_5D2C978C8C50",
    "uploadTime": "2026-03-06T16:30:00"
  },
  "timestamp": "2026-03-06T16:30:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/file/upload' \
  -H 'Authorization: Bearer <accessToken>' \
  -F 'file=@/Users/lfc/Desktop/GB-T-19001.pdf'
```

---

## 4.2 分页查询文件列表

- 方法：`GET`
- 路径：`/agent-backend/file/page`
- 鉴权：需要登录

查询参数：

1. `pageNo`：可选，默认 `1`
2. `pageSize`：可选，默认 `20`，最大 `100`
3. `keyword`：可选，按文件名模糊查询

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "pageNo": 1,
    "pageSize": 20,
    "total": 1,
    "records": [
      {
        "fileId": 12,
        "fileName": "GB-T-19001.pdf",
        "fileType": "PDF",
        "fileSize": 638227,
        "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
        "parseStatus": 0,
        "parseStatusName": "未解析",
        "vectorStatus": "PENDING",
        "vectorStatusName": "待构建",
        "vectorChunkCount": 0,
        "contentBlockCount": 0,
        "parseTaskNo": "FILE_INIT_5D2C978C8C50",
        "parseError": null,
        "uploadTime": "2026-03-06T16:30:00",
        "parsedAt": null,
        "parseResult": null
      }
    ]
  },
  "timestamp": "2026-03-06T16:30:03.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/file/page?pageNo=1&pageSize=20&keyword=GB' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.3 查询文件详情

- 方法：`GET`
- 路径：`/agent-backend/file/{fileId}`
- 鉴权：需要登录

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "fileName": "GB-T-19001.pdf",
    "fileType": "PDF",
    "fileSize": 638227,
    "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
    "parseStatus": 2,
    "parseStatusName": "解析成功",
    "vectorStatus": "READY",
    "vectorStatusName": "构建成功",
    "vectorChunkCount": 128,
    "contentBlockCount": 163,
    "parseTaskNo": "FILE_PARSE_5D2C978C8C50",
    "parseError": null,
    "uploadTime": "2026-03-06T16:30:00",
    "parsedAt": "2026-03-06T16:30:11",
    "parseResult": {
      "parseEngine": "GLM_OCR",
      "pageCount": 12,
      "parseTime": "2026-03-06T16:30:09",
      "markdownPreview": "# 标准名称\n\n1 范围\n..."
    }
  },
  "timestamp": "2026-03-06T16:30:12.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/file/12' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.4 开始解析（手动触发）

- 方法：`POST`
- 路径：`/agent-backend/file/{fileId}/parse/start`
- 鉴权：需要登录
- 说明：将该文件投递到 Kafka 解析队列

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "fileName": "GB-T-19001.pdf",
    "fileType": "PDF",
    "fileSize": 638227,
    "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
    "parseStatus": 0,
    "parseTaskNo": "FILE_PARSE_99AA11BB22CC",
    "uploadTime": "2026-03-06T16:30:00"
  },
  "timestamp": "2026-03-06T16:30:10.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/file/12/parse/start' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.5 重试解析

- 方法：`POST`
- 路径：`/agent-backend/file/{fileId}/parse/retry`
- 鉴权：需要登录
- 说明：仅当文件为失败状态（`parseStatus=3`）时可重试

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "fileName": "GB-T-19001.pdf",
    "fileType": "PDF",
    "fileSize": 638227,
    "ossUrl": "https://your-oss/agent-file/2026/03/12.pdf",
    "parseStatus": 0,
    "parseTaskNo": "FILE_PARSE_99AA11BB22CC",
    "uploadTime": "2026-03-06T16:30:00"
  },
  "timestamp": "2026-03-06T16:31:02.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/file/12/parse/retry' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.6 文件重命名

- 方法：`PUT`
- 路径：`/agent-backend/file/{fileId}/name`
- 鉴权：需要登录

请求体：

```json
{
  "fileName": "GB-T-19001-重命名.pdf"
}
```

curl 示例：

```bash
curl -X PUT 'http://localhost:38888/agent-backend/file/12/name' \
  -H 'Authorization: Bearer <accessToken>' \
  -H 'Content-Type: application/json' \
  -d '{"fileName":"GB-T-19001-重命名.pdf"}'
```

---

## 4.7 删除文件（逻辑删除）

- 方法：`DELETE`
- 路径：`/agent-backend/file/{fileId}`
- 鉴权：需要登录

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "deleted": true
  },
  "timestamp": "2026-03-06T18:10:00.000+08:00"
}
```

curl 示例：

```bash
curl -X DELETE 'http://localhost:38888/agent-backend/file/12' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.8 批量删除文件（逻辑删除）

- 方法：`POST`
- 路径：`/agent-backend/file/batch-delete`
- 鉴权：需要登录

请求体：

```json
{
  "fileIds": [12, 13, 14]
}
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "requestedCount": 3,
    "deletedCount": 2,
    "deletedFileIds": [12, 13],
    "skippedFileIds": [14]
  },
  "timestamp": "2026-03-06T18:10:20.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/file/batch-delete' \
  -H 'Authorization: Bearer <accessToken>' \
  -H 'Content-Type: application/json' \
  -d '{"fileIds":[12,13,14]}'
```

---

## 4.9 查询解析元数据详情

- 方法：`GET`
- 路径：`/agent-backend/file/{fileId}/metadata`
- 鉴权：需要登录

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "parseEngine": "GLM_OCR",
    "pageCount": 12,
    "parseTime": "2026-03-06T16:30:09",
    "markdownContent": "# 标准名称\\n\\n1 范围...",
    "parseJsonPreview": "{\"id\":\"task_xxx\",\"md_results\":\"...\"}",
    "contentBlockCount": 163,
    "vectorChunkCount": 128
  },
  "timestamp": "2026-03-06T18:10:40.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/file/12/metadata' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 4.10 查询结构化元数据分页

- 方法：`GET`
- 路径：`/agent-backend/file/{fileId}/contents`
- 鉴权：需要登录

查询参数：

1. `pageNo`：可选，默认 `1`
2. `pageSize`：可选，默认 `20`，最大 `100`
3. `contentType`：可选，按类型筛选（如 `title`、`paragraph`、`table`）

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "fileId": 12,
    "pageNo": 1,
    "pageSize": 20,
    "total": 163,
    "records": [
      {
        "id": 2001,
        "pageNo": 1,
        "contentType": "title",
        "contentTextPreview": "1 范围",
        "contentJsonPreview": "{\"label\":\"title\",\"content\":\"1 范围\"}",
        "sortNo": 1
      }
    ]
  },
  "timestamp": "2026-03-06T18:11:00.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/file/12/contents?pageNo=1&pageSize=20&contentType=title' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 5. Axios 调用示例

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend",
  timeout: 30000,
});

const authHeader = (accessToken: string) => ({
  headers: { Authorization: `Bearer ${accessToken}` },
});

export const fileApi = {
  upload(accessToken: string, file: File) {
    const formData = new FormData();
    formData.append("file", file);
    return http.post("/file/upload", formData, authHeader(accessToken));
  },

  page(accessToken: string, params: { pageNo?: number; pageSize?: number; keyword?: string }) {
    return http.get("/file/page", { ...authHeader(accessToken), params });
  },

  detail(accessToken: string, fileId: number) {
    return http.get(`/file/${fileId}`, authHeader(accessToken));
  },

  rename(accessToken: string, fileId: number, fileName: string) {
    return http.put(`/file/${fileId}/name`, { fileName }, authHeader(accessToken));
  },

  remove(accessToken: string, fileId: number) {
    return http.delete(`/file/${fileId}`, authHeader(accessToken));
  },

  batchDelete(accessToken: string, fileIds: number[]) {
    return http.post(`/file/batch-delete`, { fileIds }, authHeader(accessToken));
  },

  startParse(accessToken: string, fileId: number) {
    return http.post(`/file/${fileId}/parse/start`, null, authHeader(accessToken));
  },

  retryParse(accessToken: string, fileId: number) {
    return http.post(`/file/${fileId}/parse/retry`, null, authHeader(accessToken));
  },

  metadata(accessToken: string, fileId: number) {
    return http.get(`/file/${fileId}/metadata`, authHeader(accessToken));
  },

  contents(
    accessToken: string,
    fileId: number,
    params: { pageNo?: number; pageSize?: number; contentType?: string }
  ) {
    return http.get(`/file/${fileId}/contents`, { ...authHeader(accessToken), params });
  },
};
```

---

## 6. 前端轮询建议

推荐前端流程：

1. 调用上传接口拿到 `fileId`。
2. 用户点击“开始解析”，调用 `/parse/start`。
3. 每 2 秒轮询一次详情或分页接口，直到状态进入终态。

终态处理：

1. `parseStatus=2`：展示解析成功结果。
2. `parseStatus=3`：展示 `parseError` 并提供“重试解析”按钮。

---

## 7. 常见错误

1. `400`：参数错误（空文件、超大小、不支持后缀）
2. `401`：未登录或 token 失效
3. `1000`：业务错误（如文件无权限、GLM OCR 配置错误）
4. `500`：系统异常
