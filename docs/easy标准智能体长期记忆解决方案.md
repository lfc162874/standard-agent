# 长期记忆解决方案

Easy 标准智能体项目

---

# 一、方案目标

本方案用于在 Easy 标准智能体系统中实现：

- 会话历史持久化
- 上下文连续对话
- 企业级长期记忆能力
- 可扩展的 Memory 架构
- 与 Spring AI Alibaba 深度集成

本方案基于 Spring AI Alibaba 的 Memory 扩展机制实现“可持久化长期记忆”。

---

# 二、整体架构设计

本系统采用三层记忆架构：

1. 持久层（MySQL）—— 长期记忆
2. 缓存层（Redis）—— 短期上下文缓存
3. 框架层（Spring AI Alibaba Memory）—— 模型调用记忆抽象层

架构流程：

用户请求
    ↓
Controller
    ↓
MemoryProvider.read(conversationId)
    ↓
构建 ChatMemory
    ↓
调用大模型
    ↓
MemoryProvider.write()
    ↓
写入 MySQL
    ↓
更新 Redis
    ↓
返回前端

---

# 三、数据结构设计

## 3.1 会话表

conversation

字段：
- id
- user_id
- title
- model_name
- create_time
- update_time
- deleted

## 3.2 会话消息表

conversation_message

字段：
- id
- conversation_id
- role (user / assistant / system)
- content
- token_count
- create_time

该表用于保存所有历史记录，实现真正的长期记忆。

---

# 四、Spring AI Alibaba Memory 机制说明

Spring AI Alibaba 提供 Memory 抽象接口。

Memory 不是简单的内存存储，而是支持通过 MemoryProvider 扩展为外部持久化存储。

核心接口：

- Memory
- MemoryProvider

通过实现自定义 MemoryProvider，可以将对话数据存入数据库或缓存系统。

---

# 五、自定义 MemoryProvider 设计

## 5.1 设计目标

- 统一管理对话上下文读取与写入
- 解耦 Controller 与存储逻辑
- 支持 MySQL + Redis 混合策略

## 5.2 读取逻辑

优先读取 Redis：

key: chat:memory:{conversationId}

若不存在：

从 MySQL 读取最近 N 条记录

再写入 Redis（设置 TTL 30 分钟）

## 5.3 写入逻辑

每次对话完成后：

1. 写入 MySQL conversation_message
2. 更新 Redis 缓存
3. 控制缓存条数（例如最近 20 条）

---

# 六、上下文截断策略

必须实现 Token 控制机制：

策略：

1. 默认读取最近 20 条
2. 若 Token 超出模型上限
3. 按时间倒序裁剪

后续优化方向：

- 引入摘要压缩
- 将早期对话压缩为 summary message
- 作为 system 角色参与后续对话

---

# 七、接口设计

## 新建会话
POST /agent-backend/conversations

## 获取会话列表
GET /agent-backend/conversations

## 获取会话详情
GET /agent-backend/conversations/{id}

## 发送消息
POST /agent-backend/conversations/{id}/chat

所有接口返回统一 ApiResponse。

---

# 八、实现规范

开发时必须遵守：

1. Controller 不直接操作数据库
2. 必须通过 Service 调用 MemoryProvider
3. 所有异常统一交由 GlobalExceptionHandler
4. 必须实现单元测试
5. 必须支持多模型扩展
6. 必须支持未来向量记忆扩展

---

# 九、可扩展能力

未来可扩展：

- 会话全文检索
- 会话导出 PDF
- 会话归档
- 会话关键词搜索
- 用户长期偏好记忆
- 向量化记忆（语义记忆）

---



# 十、总结

本方案基于 Spring AI Alibaba Memory 扩展能力，实现：

- 可持久化长期记忆
- 高性能上下文缓存
- 企业级可扩展架构

该方案既符合框架设计理念，也满足企业级智能体系统的长期演进需求。

（文档结束）

