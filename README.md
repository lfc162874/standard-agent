# Easy Standard Agent

`spring_ai_standard_agent` 是一个标准智能体示例项目，包含后端服务、前端页面和项目文档。

## 项目结构

- `agent_backend/`: Spring Boot 后端（Java 21、Maven）
- `easy-standard-frontend/`: 前端项目（Vue 3 + Vite + TypeScript）
- `docs/`: 接口文档与方案文档

## 本地启动

### 1) 后端

```bash
cd agent_backend
mvn spring-boot:run
```

后端配置位于 `agent_backend/src/main/resources/application.yml`，请优先通过环境变量注入数据库、JWT、模型 API Key、OSS 等敏感配置。

### 2) 前端

```bash
cd easy-standard-frontend
npm install
npm run dev
```

## 安全说明

- 仓库默认不包含真实密钥。
- 请勿提交任何 `.env`、密钥文件、私有证书或生产凭据。

