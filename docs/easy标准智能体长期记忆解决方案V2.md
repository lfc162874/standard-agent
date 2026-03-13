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

# 十、基于 ModelHook 的长期记忆管理

Spring AI Alibaba 在高级能力中提供 ModelHook 机制，可在模型调用前后插入自定义逻辑。

这意味着：

长期记忆不仅可以在 Service 层控制，还可以在模型调用生命周期中自动管理。

---

## 10.1 ModelHook 的作用

ModelHook 允许开发者：

1. 在模型调用前读取长期记忆
2. 在模型返回后写入长期记忆
3. 自动控制上下文拼接
4. 实现跨 Agent 的统一记忆管理

---

## 10.2 推荐使用方式

在本项目中建议：

### 调用前（before hook）

- 根据 conversationId 读取最近 N 条历史
- 注入到 ChatMemory
- 执行 Token 截断策略

### 调用后（after hook）

- 将 user + assistant 消息写入 MySQL
- 更新 Redis 缓存
- 可选择写入向量数据库（用于语义记忆）

这种方式比在 Controller 手动拼接更规范。

---

# 十一、基于 Tool 的长期记忆写入

Spring AI Alibaba 支持 Tool 调用机制。

可以设计专用工具：

例如：

- save_user_preference
- save_standard_summary
- save_key_fact

当模型判断某些信息值得长期保存时，可主动调用 Tool 写入长期记忆。

---

## 11.1 Tool 写入长期记忆示例场景

例如：

用户说：
“我们公司主要做医疗器械生产。”

模型可以调用：

save_user_profile_tool

将数据写入长期记忆表：

user_profile_memory

---

## 11.2 与普通会话历史的区别

| 类型 | 存储位置 | 用途 |
|------|----------|------|
| 会话历史 | conversation_message | 保留完整对话 |
| 长期事实记忆 | memory_fact 表 | 结构化长期信息 |
| 语义记忆 | 向量数据库 | 语义召回 |

Tool 写入的长期记忆属于“结构化长期信息”。

---

# 十二、推荐最终架构

本项目长期记忆建议采用三层：

1. 会话历史记忆（MySQL）
2. 结构化事实记忆（Tool 写入）
3. 语义向量记忆（向量数据库）

配合：

- ModelHook 统一生命周期管理
- MemoryProvider 负责底层读写
- Redis 做上下文缓存

---

# 十三、总结

本系统长期记忆体系应包括：

- MySQL 持久化会话历史
- Redis 上下文缓存
- ModelHook 生命周期管理
- Tool 主动写入结构化长期记忆
- 未来支持向量语义记忆扩展

该方案符合企业级智能体架构设计，可支持复杂 Agent 演进。

# 十四、引入 ModelHook 统一管理模型生命周期

## 14.1 引入目的

在当前系统已实现：

- MySQL 会话历史持久化
- Redis 会话上下文缓存
- MemoryProvider 短期记忆

为了进一步提升架构可扩展性与解耦能力，引入 ModelHook 机制，用于统一管理模型调用前后的生命周期逻辑。

ModelHook 不替代 Memory，而是对 Memory 进行统一调度与管理。

---

## 14.2 架构调整说明

引入 ModelHook 后，整体调用流程调整为：

Controller
  ↓
Service（仅处理业务逻辑）
  ↓
ModelHook.before()
  - 注入历史会话
  - 注入角色设定
  - 注入 System Prompt
  - 控制 Token 截断策略
  ↓
调用大模型
  ↓
ModelHook.after()
  - 写入 MySQL 会话历史
  - 更新 Redis 会话缓存
  - 预留结构化长期记忆写入扩展点

通过该方式，将“记忆拼接逻辑”从 Service 层抽离。

---

## 14.3 beforeHook 设计规范

职责：

1. 根据 conversationId 查询最近 N 条历史
2. 按时间顺序组装 Message 列表
3. 插入 System Prompt
4. 插入当前角色 Prompt
5. 执行最大 Token 限制裁剪策略

要求：

- 禁止在 Service 层重复拼接上下文
- 所有模型调用必须经过 ModelHook

---

## 14.4 afterHook 设计规范

职责：

1. 保存 user 消息
2. 保存 assistant 消息
3. 更新 Redis 中 conversationId 对应缓存
4. 记录调用日志（可选）
5. 预留 Tool 写入长期记忆接口

扩展能力：

- 后续可在此增加语义向量化存储
- 可增加敏感词审计
- 可增加调用统计

---

## 14.5 为什么必须引入 ModelHook

若不引入：

- 每个 Service 都需要手动拼接历史
- 多 Agent 时逻辑重复
- Tool 调用与 RAG 难以统一管理
- 长期记忆扩展成本高

引入后优势：

- 统一入口
- 高内聚低耦合
- 支持多 Agent 扩展
- 支持未来 RAG 与结构化记忆升级

---

## 14.6 当前阶段实施策略

当前阶段实施目标：

1. 引入基础 ModelHook
2. 实现 before 注入历史 + after 保存对话
3. 保持现有 MemoryProvider 不变

暂不实现：

- 自动结构化记忆抽取
- 向量数据库写入

保证系统稳定后，再进行二期升级。

---

# 十五、最终长期记忆与生命周期架构总结

本系统最终推荐架构为三层记忆体系 + 生命周期统一管理：

第一层：会话历史记忆（MySQL）
第二层：结构化长期事实记忆（Tool 扩展）
第三层：语义向量记忆（可扩展）

配合：

- Redis 上下文缓存
- MemoryProvider 作为短期记忆
- ModelHook 统一模型生命周期管理

该架构支持企业级多 Agent 扩展，具备良好的可维护性与可演进能力。

（文档结束）

