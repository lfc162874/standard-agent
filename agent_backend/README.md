# Easy标准智能体后端脚手架

该目录为后端项目根目录：`agent_backend`。

## 技术栈

- Java 17
- Spring Boot 3.4.x
- Spring Web / Validation / Security / AOP / Cache
- MyBatis-Plus（Boot3 Starter）
- Redis
- Elasticsearch High Level Client
- Springdoc OpenAPI

## 包结构

基础包：`com.easyai.standardagent`

- `controller`：接口层
- `service`：业务层
- `repository`：数据访问层（MyBatis-Plus Mapper）
- `domain`：实体
- `dto`：请求对象
- `vo`：响应对象
- `config`：安全、OpenAPI、缓存、日志AOP
- `exception`：全局异常处理
- `agent`：Agent 调度
- `ai`：模型接入
- `common`：常量、枚举、统一返回
- `util`：工具类

## 已实现接口（统一前缀 `/agent-backend`）

### 公共接口

- `GET /agent-backend/health`
- `POST /agent-backend/chat/ask`（基础智能问答，支持 Qwen3-Plus）
- `GET /agent-backend/clauses/{id}`
- `POST /agent-backend/clauses/search`
- `POST /agent-backend/standards/diff`
- `POST /agent-backend/standards/draft`
- `POST /agent-backend/implementation`

### 认证接口

- `POST /agent-backend/auth/register`（注册）
- `POST /agent-backend/auth/login`（登录）
- `POST /agent-backend/auth/refresh`（刷新令牌）
- `POST /agent-backend/auth/logout`（登出，需携带 accessToken）
- `POST /agent-backend/auth/change-password`（改密，需携带 accessToken）
- `GET /agent-backend/auth/me`（当前用户信息，需携带 accessToken）

## 运行与测试

```bash
cd agent_backend
mvn spring-boot:run
```

```bash
cd agent_backend
mvn test
```

Swagger 地址（启动后）：

- `http://localhost:38888/swagger-ui.html`
- `http://localhost:38888/v3/api-docs`

## 配置说明

`src/main/resources/application.yml` 已提供以下基础配置占位：

- MySQL（默认库名 `db_standard_agent`，支持环境变量覆盖）
- Redis
- Elasticsearch
- Agent 模型参数（`agent.model.provider` 支持 `dashscope` / `mock`）
- DashScope（Qwen）模型参数（在 `application.yml` 直接配置 `spring.ai.dashscope`）
- JWT（访问令牌 + 刷新令牌有效期）
- 日志级别与 traceId 输出

可按环境扩展 `application-dev.yml` / `application-prod.yml`。

数据库脚本：

- `src/main/resources/sql/mysql/00_init_db_standard_agent.sql`（建库+建表一体化）
- `src/main/resources/sql/mysql/01_create_database.sql`（仅建库）
- `src/main/resources/sql/mysql/02_create_tables.sql`（仅建表）

默认管理员（仅 `t_user` 为空时自动初始化）：

- username: `admin`
- password: `Admin@123456`

生产环境请务必修改默认密码或关闭自动初始化：

```yaml
app:
  auth:
    bootstrap-admin-enabled: false
```
