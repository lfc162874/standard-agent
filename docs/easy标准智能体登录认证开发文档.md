# Easy标准智能体 - 登录与认证开发文档（完整版）

## 1. 目标

本阶段交付完整的认证闭环能力：

1. 用户注册。
2. 用户登录（用户名 + 密码）。
3. JWT 访问令牌鉴权。
4. 刷新令牌（Refresh Token）续签。
5. 用户登出（撤销刷新令牌）。
6. 用户改密（改密后强制旧登录态失效）。
7. 当前登录用户信息查询。

---

## 2. 数据库要求

- 数据库名必须为：`db_standard_agent`
- 推荐版本：MySQL 8+
- 字符集：`utf8mb4`
- 排序规则：`utf8mb4_general_ci`

SQL 文件位置：

- 一体化初始化（建库 + 建表）：
  - `agent_backend/src/main/resources/sql/mysql/00_init_db_standard_agent.sql`
- 仅建库：
  - `agent_backend/src/main/resources/sql/mysql/01_create_database.sql`
- 仅建表：
  - `agent_backend/src/main/resources/sql/mysql/02_create_tables.sql`

---

## 3. 建表规范（必须遵守）

1. 表名统一 `t_` 前缀，例如 `t_user`、`t_refresh_token`。
2. 字段命名统一使用 `snake_case`，禁止驼峰。
3. 主键统一：`id BIGINT UNSIGNED AUTO_INCREMENT`。
4. 业务表统一包含审计字段：
   - `created_at`
   - `updated_at`
   - `is_deleted`
5. 关键字段必须添加约束或索引：
   - 唯一字段建唯一索引。
   - 高频查询字段建普通索引。
6. 所有字段必须有清晰 `COMMENT`。

---

## 4. 认证相关表

### 4.1 用户表 `t_user`

用于存储登录主体信息：用户名、密码、角色、状态等。

### 4.2 刷新令牌表 `t_refresh_token`

用于存储刷新令牌摘要（不存明文令牌）：

- `token_hash`：Refresh Token 的 SHA-256 摘要（唯一）
- `expires_at`：过期时间
- `revoked_at`：撤销时间（null 表示可用）
- `user_id`：关联用户 ID

说明：

- 服务端仅返回一次明文 `refreshToken` 给客户端。
- 数据库只保存 `token_hash`，降低泄露风险。
- 刷新时执行“令牌轮换（rotation）”：旧 refresh token 立即作废。

---

## 5. 开发步骤

### 步骤 1：执行数据库脚本

方式 A（推荐，一次执行）：

```sql
source agent_backend/src/main/resources/sql/mysql/00_init_db_standard_agent.sql;
```

方式 B（分步执行）：

```sql
source agent_backend/src/main/resources/sql/mysql/01_create_database.sql;
source agent_backend/src/main/resources/sql/mysql/02_create_tables.sql;
```

### 步骤 2：配置数据库连接

配置文件：`agent_backend/src/main/resources/application.yml`

关键项：

- `spring.datasource.url` 默认指向 `db_standard_agent`
- `spring.datasource.driver-class-name` 为 `com.mysql.cj.jdbc.Driver`
- `spring.datasource.username/password` 建议走环境变量

### 步骤 3：配置 JWT

配置项：

```yaml
security:
  jwt:
    secret: ${JWT_SECRET:...}
    expire-seconds: ${JWT_EXPIRE_SECONDS:7200}
    refresh-expire-seconds: ${JWT_REFRESH_EXPIRE_SECONDS:604800}
```

### 步骤 4：启动服务

```bash
cd agent_backend
mvn spring-boot:run
```

### 步骤 5：联调认证接口

先注册或使用默认管理员登录，再进行 `me/refresh/logout/change-password` 验证。

---

## 6. 接口清单（统一前缀 `/agent-backend`）

### 6.1 注册

```http
POST /agent-backend/auth/register
Content-Type: application/json

{
  "username": "demo_user",
  "password": "Pass123456",
  "nickname": "演示用户"
}
```

### 6.2 登录

```http
POST /agent-backend/auth/login
Content-Type: application/json

{
  "username": "demo_user",
  "password": "Pass123456"
}
```

返回字段示例：

- `accessToken`
- `refreshToken`
- `tokenType`（固定 `Bearer`）
- `expiresIn`（access token 秒数）
- `refreshExpiresIn`（refresh token 秒数）
- `user`（当前用户信息）

### 6.3 获取当前用户信息

```http
GET /agent-backend/auth/me
Authorization: Bearer <accessToken>
```

### 6.4 刷新令牌

```http
POST /agent-backend/auth/refresh
Content-Type: application/json

{
  "refreshToken": "<refreshToken>"
}
```

说明：

- 成功后返回新的 `accessToken` 与新的 `refreshToken`。
- 旧 `refreshToken` 会被立即撤销，不能重复使用。

### 6.5 登出

```http
POST /agent-backend/auth/logout
Authorization: Bearer <accessToken>
```

说明：

- 登出会撤销当前用户全部未撤销的 refresh token。

### 6.6 修改密码

```http
POST /agent-backend/auth/change-password
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "oldPassword": "Pass123456",
  "newPassword": "Pass654321"
}
```

说明：

- 修改成功后会撤销该用户全部 refresh token，强制重新登录。

---

## 7. 认证流程说明

1. 客户端调用 `/auth/login`，服务端校验用户名密码。
2. 登录成功后返回 `accessToken + refreshToken`。
3. 客户端访问受保护接口时，Header 携带 `Authorization: Bearer <accessToken>`。
4. Access Token 过期后，客户端调用 `/auth/refresh` 用 refresh token 换新令牌。
5. 服务端会校验 refresh token 是否存在、是否未撤销、是否未过期，再签发新令牌并撤销旧 refresh token。
6. 用户主动登出或改密时，服务端撤销 refresh token，阻断后续续签。

---

## 8. 密码与安全策略

1. 密码使用 BCrypt 存储，不存明文。
2. 密码复杂度要求：8~32 位，且包含字母和数字。
3. Refresh Token 只存 SHA-256 摘要，不落库明文。
4. 访问受保护接口仅接受 `tokenType=access` 的 JWT。
5. 生产环境必须替换 `JWT_SECRET`。

---

## 9. 默认管理员初始化

当 `t_user` 为空且配置开启时，启动自动初始化管理员：

- 用户名：`admin`
- 密码：`Admin@123456`

关闭方式：

```yaml
app:
  auth:
    bootstrap-admin-enabled: false
```

---

## 10. 已交付清单

1. 认证服务：`register/login/refresh/logout/me/change-password`
2. JWT 组件：`JwtProperties`、`JwtTokenProvider`、`JwtAuthenticationFilter`
3. 安全配置：JWT 无状态认证 + 统一 401/403 JSON 响应
4. 数据表：`t_user`、`t_refresh_token`
5. SQL 脚本：建库、建表、一体化初始化脚本
6. 测试：认证服务单元测试与认证控制层测试
