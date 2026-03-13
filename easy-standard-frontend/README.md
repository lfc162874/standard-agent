# Easy 标准智能体前端脚手架

该目录为前端项目根目录：`easy-standard-frontend`。

## 技术栈

- Vue 3 + Vite + TypeScript
- Vue Router 4
- Pinia
- Axios
- Element Plus
- Vitest

## 环境要求

- Node.js：建议使用 `20.19.1`
- nvm：推荐使用

## 启动方式

```bash
cd easy-standard-frontend
nvm use
npm install
npm run dev
```

## 目录结构

```text
src/
  api/        # 接口调用封装
  assets/     # 静态资源
  components/ # 通用组件
  views/      # 页面组件
  router/     # 路由配置
  store/      # Pinia 状态管理
  utils/      # 工具函数
  plugins/    # 插件注册
  styles/     # 全局样式
```

## 业务模块路由

- `/login`：登录页（账号密码 / 手机号）
- `/assistant`：标准智能助手（问答工作台）
- `/clauses`：条款问答模块
- `/standards/diff`：差异分析模块
- `/standards/draft`：标准草案生成模块
- `/implementation`：实施建议模块

## 接口前缀

- Axios `baseURL`: `/agent-backend`
- 开发代理目标：`http://localhost:38888`

## 认证联调说明

- 已对接接口：`/auth/login`、`/auth/refresh`、`/auth/me`、`/auth/logout`、`/auth/change-password`、`/auth/register`
- 登录页当前可与后端联调的是“账号密码登录”模式
- “手机号登录”保留 UI 与交互，但短信登录接口文档未提供，暂未启用真实接口

## 智能问答联调说明

- 问答页：`/assistant`
- 已对接接口：`POST /chat/ask`
- 请求体：`{ question: string }`（最大 4000 字符）
- 返回体：`{ question, answer }`
- 请求会自动带 `Authorization: Bearer <accessToken>`，401 会走自动刷新后重试

## 测试

```bash
npm run test
```
