# Easy标准智能体 - 登录认证接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调登录认证相关接口。

- 统一接口前缀：`/agent-backend`
- 统一响应结构：`ApiResponse<T>`
- 返回时间字段：`timestamp`（ISO 8601）

后端当前实现的认证接口如下：

1. 用户注册
2. 用户登录
3. 刷新令牌
4. 获取当前用户信息
5. 退出登录
6. 修改密码

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
POST http://localhost:38888/agent-backend/auth/login
```

### 2.2 通用请求头

不需要认证的接口：

```http
Content-Type: application/json
```

需要认证的接口：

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

## 3.1 用户注册

- 方法：`POST`
- 路径：`/agent-backend/auth/register`
- 是否需要登录：否

请求体：

```json
{
  "username": "demo_user",
  "password": "Pass123456",
  "nickname": "演示用户"
}
```

参数约束：

- `username`: 必填，长度 4~32
- `password`: 必填，长度 8~32，且需包含字母和数字
- `nickname`: 必填，最大 64

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "id": 10,
    "username": "demo_user",
    "nickname": "演示用户",
    "roleCode": "USER"
  },
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/auth/register' \
  -H 'Content-Type: application/json' \
  -d '{
    "username": "demo_user",
    "password": "Pass123456",
    "nickname": "演示用户"
  }'
```

---

## 3.2 用户登录

- 方法：`POST`
- 路径：`/agent-backend/auth/login`
- 是否需要登录：否

请求体：

```json
{
  "username": "demo_user",
  "password": "Pass123456"
}
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "accessToken": "<JWT_ACCESS_TOKEN>",
    "refreshToken": "<REFRESH_TOKEN>",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "refreshExpiresIn": 604800,
    "user": {
      "id": 10,
      "username": "demo_user",
      "nickname": "演示用户",
      "roleCode": "USER"
    }
  },
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

前端处理建议：

- `accessToken`：放内存或短期存储，用于请求头
- `refreshToken`：用于换新 token，注意安全存储
- 所有需要登录的请求头统一加：`Authorization: Bearer <accessToken>`

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/auth/login' \
  -H 'Content-Type: application/json' \
  -d '{
    "username": "demo_user",
    "password": "Pass123456"
  }'
```

---

## 3.3 刷新令牌

- 方法：`POST`
- 路径：`/agent-backend/auth/refresh`
- 是否需要登录：否（使用 refreshToken）

请求体：

```json
{
  "refreshToken": "<REFRESH_TOKEN>"
}
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "accessToken": "<NEW_JWT_ACCESS_TOKEN>",
    "refreshToken": "<NEW_REFRESH_TOKEN>",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "refreshExpiresIn": 604800,
    "user": {
      "id": 10,
      "username": "demo_user",
      "nickname": "演示用户",
      "roleCode": "USER"
    }
  },
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

注意：

- 后端采用 refresh token 轮换机制。
- 刷新成功后，旧 refresh token 会失效，前端必须覆盖保存新 token。

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/auth/refresh' \
  -H 'Content-Type: application/json' \
  -d '{
    "refreshToken": "<REFRESH_TOKEN>"
  }'
```

---

## 3.4 获取当前用户信息

- 方法：`GET`
- 路径：`/agent-backend/auth/me`
- 是否需要登录：是

请求头：

```http
Authorization: Bearer <accessToken>
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "id": 10,
    "username": "demo_user",
    "nickname": "演示用户",
    "roleCode": "USER"
  },
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/auth/me' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.5 退出登录

- 方法：`POST`
- 路径：`/agent-backend/auth/logout`
- 是否需要登录：是

请求头：

```http
Authorization: Bearer <accessToken>
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": null,
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

说明：

- 后端会撤销当前用户全部可用 refresh token。
- 前端应同时清空本地 `accessToken` 与 `refreshToken`。

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/auth/logout' \
  -H 'Authorization: Bearer <accessToken>'
```

---

## 3.6 修改密码

- 方法：`POST`
- 路径：`/agent-backend/auth/change-password`
- 是否需要登录：是

请求头：

```http
Authorization: Bearer <accessToken>
Content-Type: application/json
```

请求体：

```json
{
  "oldPassword": "Pass123456",
  "newPassword": "Pass654321"
}
```

参数约束：

- `oldPassword`: 必填
- `newPassword`: 必填，长度 8~32，且需包含字母和数字

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": null,
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

说明：

- 修改密码后，后端会撤销该用户全部 refresh token。
- 前端建议改密成功后跳转登录页，要求用户重新登录。

curl 示例：

```bash
curl -X POST 'http://localhost:38888/agent-backend/auth/change-password' \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer <accessToken>' \
  -d '{
    "oldPassword": "Pass123456",
    "newPassword": "Pass654321"
  }'
```

---

## 4. 认证错误码与前端处理

常见错误响应示例：

```json
{
  "success": false,
  "code": "401",
  "message": "未认证或认证已失效",
  "data": null,
  "timestamp": "2026-03-04T15:10:00.000+08:00"
}
```

错误码说明：

- `400`: 请求参数错误
- `401`: 未认证或认证已失效
- `403`: 无访问权限
- `1000`: 业务处理失败（如用户名已存在、密码错误、旧密码错误等）
- `500`: 系统异常

前端处理建议：

- 收到 `401`：尝试调用刷新接口；刷新失败则跳转登录页。
- 收到 `403`：提示无权限。
- 收到 `1000`：直接展示 `message`。

---

## 5. 推荐调用顺序

1. 注册（可选）
2. 登录，拿到 `accessToken` + `refreshToken`
3. 业务请求携带 `Authorization` 访问受保护接口
4. `accessToken` 失效时调用刷新接口
5. 用户主动退出时调用登出接口并清空本地 token

---

## 6. 前端 Axios 示例（可直接改造）

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend",
  timeout: 10000,
});

export const authApi = {
  register: (payload: { username: string; password: string; nickname: string }) =>
    http.post("/auth/register", payload),

  login: (payload: { username: string; password: string }) =>
    http.post("/auth/login", payload),

  refresh: (refreshToken: string) =>
    http.post("/auth/refresh", { refreshToken }),

  me: (accessToken: string) =>
    http.get("/auth/me", {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  logout: (accessToken: string) =>
    http.post(
      "/auth/logout",
      {},
      {
        headers: { Authorization: `Bearer ${accessToken}` },
      }
    ),

  changePassword: (
    accessToken: string,
    payload: { oldPassword: string; newPassword: string }
  ) =>
    http.post("/auth/change-password", payload, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),
};
```
