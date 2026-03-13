# 前端开发文档 - Easy标准智能体项目

---

# 一、项目概述

本文档为 AI 或前端开发人员提供前端开发规范及脚手架搭建指南，确保 Easy 标准智能体项目的前端开发统一规范、高效可维护。

目标：
- 搭建标准化 Vue 3 前端项目脚手架
- 统一前端目录结构与命名规范
- 提供全局状态管理、接口调用、异常处理规范
- 按模块化开发，便于迭代与扩展
- 明确前端代码规范，便于 AI 按文档开发

---

# 二、项目结构规范

基础目录结构：
```
src/
  api/        - 接口调用封装
  assets/     - 静态资源 (图片、字体、图标)
  components/ - 通用组件
  views/      - 页面组件
  router/     - 路由配置
  store/      - 状态管理 (Pinia)
  utils/      - 工具函数
  plugins/    - 插件注册
  styles/     - 全局样式
  App.vue     - 根组件
  main.ts     - 项目入口
```

## 2.1 命名规范

- 文件名：`kebab-case`，例如 `user-profile.vue`
- 组件名：`PascalCase`，例如 `UserProfile.vue`
- 变量名/函数名：`camelCase`
- API 接口函数：统一在 `api/` 下管理，按模块分文件，如 `clausesApi.ts`
- Store 模块：`store/modules/clauses.ts`

## 2.2 模块化开发

1. **公共模块**：
   - 组件库：按钮、表单、表格、弹窗、加载状态等
   - 工具函数：日期格式化、深拷贝、节流/防抖
   - 样式变量：颜色、字体、间距
2. **功能模块**：
   - 条款问答模块
   - 差异分析模块
   - 标准草案生成模块
   - 实施建议模块
3. **路由与页面**：
   - 每个模块对应独立路由
   - 页面文件放在 `views/` 下
   - 路由配置在 `router/index.ts`
4. **状态管理**：
   - Pinia 进行全局状态管理
   - 每个模块单独 store 文件

---

# 三、脚手架搭建指南

## 3.1 创建 Vue 3 项目

- 使用 Vite 搭建项目：
```bash
npm create vite@latest easy-standard-frontend
```
- 选择 Vue + TypeScript 模板
- 安装依赖：
```bash
npm install vue-router@4 pinia axios element-plus lodash
```

## 3.2 全局配置

1. **API 接口统一前缀**
```ts
// api/http.ts
import axios from 'axios';

const http = axios.create({
  baseURL: '/agent-backend', // 已更新为后端新前缀
  timeout: 5000,
});

export default http;
```
2. **全局样式与主题变量**
- 使用 `styles/variables.scss` 定义颜色、字体、间距
- 全局引入到 `main.ts`

3. **全局组件注册**
- 使用 `plugins/global-components.ts` 自动注册公共组件

4. **路由管理**
- 统一使用 `router/index.ts`
- 路由命名规范：模块名_页面名，例如 `clauses_list`

5. **状态管理**
- Pinia 创建模块 store
```ts
import { defineStore } from 'pinia';

export const useClausesStore = defineStore('clauses', {
  state: () => ({ list: [] }),
  actions: {
    setClauses(data) { this.list = data; }
  }
});
```

---

# 四、开发规范

1. **组件开发规范**
   - 单一职责，文件不超过 300 行
   - 使用 props 和 emits 进行父子组件通信
   - 使用 TypeScript 严格类型
   - 组件命名统一 PascalCase
2. **API 调用规范**
   - 所有接口统一封装在 `api/` 下
   - 接口返回统一格式 `ApiResponse<T>`
   - 捕获异常统一提示
3. **状态管理规范**
   - 每个模块 store 独立管理
   - 使用 actions 进行状态修改
   - 使用 getters 进行状态计算
4. **样式规范**
   - 使用 SCSS 或 CSS Variables 管理全局样式
   - 避免内联样式
5. **日志与调试**
   - 在开发模式打印详细日志
   - 生产环境禁用 console.log
6. **异常处理**
   - 接口异常统一提示
   - 页面异常使用全局错误组件展示
7. **单元测试**
   - 使用 Vitest 或 Jest 对组件与工具函数进行单元测试
   - 每个模块至少 70% 覆盖率

---

# 五、后续开发步骤

1. 搭建 Vue 3 + Vite 项目，配置 TypeScript、路由、Pinia
2. 建立全局样式与组件库
3. 封装统一 API 调用模块
4. 配置路由与页面模板
5. 分模块开发核心功能页面：
   - 条款问答
   - 差异分析
   - 标准草案生成
   - 实施建议
6. 编写单元测试，确保模块可独立运行和组合运行
7. 配置 Docker 构建和容器化部署

---

# 六、最佳实践建议

- 遵循 Vue 官方风格指南
- 组件与页面低耦合，高内聚
- API 与状态管理解耦
- 使用 TypeScript 严格类型，减少运行错误
- 定期生成 Storybook 或组件文档
- 与后端保持接口文档同步，统一 ApiResponse 格式

---

（文档结束）

