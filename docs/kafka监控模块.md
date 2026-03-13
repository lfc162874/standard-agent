我给你整理成了一份 **纯文档版（无代码）** 的 Kafka 监控模块设计文档，适合直接交给 **AI 或开发人员按照规范实现**。文档更偏 **产品 + 技术设计说明**，而不是实现细节。

你可以保存为：

**`kafka-monitor-module-design.md`**

---

# Kafka 监控模块设计文档

## 一、模块背景

在系统运行过程中，大量业务数据通过 Kafka 进行异步消息传递。如果 Kafka 出现以下问题：

* 消息积压
* 消费异常
* Topic 数据异常
* Consumer Group 未正常消费

将直接影响系统稳定性。因此需要在系统中提供 **Kafka 监控模块**，帮助开发人员与运维人员实时查看 Kafka 运行状态与消息情况。

该模块的目标是提供 **可视化 Kafka 监控能力**，便于排查消息系统问题。

---

# 二、模块目标

Kafka 监控模块主要实现以下目标：

1. 提供 Kafka Topic 信息查看能力
2. 提供 Consumer Group 消费情况监控
3. 提供 Topic 最近消息查看能力
4. 提供 Topic 分区与副本信息查看
5. 提供消费 Lag（积压量）监控
6. 帮助快速定位 Kafka 消费异常问题

---

# 三、模块定位

Kafka 监控模块属于 **系统运维与调试工具模块**，主要用于：

* 系统运维
* 开发调试
* 消息排查
* 消费异常分析

该模块不参与业务逻辑，仅用于 **Kafka 状态观测与消息查看**。

---

# 四、系统架构

Kafka 监控模块整体架构如下：

```
前端监控界面
        │
        │ REST API
        ▼
Kafka Monitor Service
        │
        │ Kafka Client
        ▼
Kafka Cluster
```

模块组成：

| 组件                | 作用          |
| ----------------- | ----------- |
| 前端监控界面            | 展示 Kafka 状态 |
| Kafka Monitor API | 提供监控数据      |
| Kafka Client      | 访问 Kafka    |
| Kafka Cluster     | Kafka 消息系统  |

---

# 五、核心功能设计

Kafka 监控模块主要提供以下功能。

## 5.1 Kafka 集群信息

展示 Kafka 集群基础信息，包括：

* Broker 节点数量
* Broker 地址
* Kafka 版本信息
* 集群状态

该信息用于判断 Kafka 集群是否正常运行。

---

## 5.2 Topic 列表查看

系统需要支持查看 Kafka 中的所有 Topic。

展示内容包括：

| 字段         | 说明                 |
| ---------- | ------------------ |
| Topic 名称   | Kafka Topic        |
| 分区数量       | Partition 数量       |
| 副本数量       | Replication Factor |
| 是否内部 Topic | Kafka 内部 Topic     |

该功能主要用于：

* 查看 Kafka Topic 结构
* 了解系统消息分布

---

## 5.3 Topic 详情查看

当用户点击某个 Topic 时，可以查看 Topic 的详细信息。

包括：

* Topic 名称
* Partition 数量
* 副本数量
* 每个 Partition 的 Leader
* 副本节点信息

该信息主要用于定位：

* 分区分布问题
* 副本异常问题

---

## 5.4 Consumer Group 监控

系统需要支持查看 Kafka 的 Consumer Group 信息。

展示内容包括：

| 字段             | 说明       |
| -------------- | -------- |
| Consumer Group | 消费组名称    |
| 状态             | 是否正常     |
| 消费 Topic       | 订阅 Topic |
| Partition 数量   | 分区数量     |

该功能用于监控：

* 是否存在未消费的 Consumer Group
* Consumer Group 是否运行正常

---

## 5.5 消费延迟（Lag）监控

Kafka 中的 Lag 表示：

```
Lag = Topic 最新 Offset - Consumer Offset
```

Lag 越大说明 **消息积压越严重**。

系统需要展示：

| Topic | Partition | 当前 Offset | 最新 Offset | Lag |
| ----- | --------- | --------- | --------- | --- |

该功能用于：

* 判断消息是否堆积
* 判断消费速度是否正常

---

## 5.6 Topic 最近消息查看

系统需要支持查看某个 Topic 的 **最近消息**。

功能说明：

用户可以选择：

* Topic
* 查看最近 N 条消息

展示内容：

| Offset | Partition | Key | Value | 时间 |
| ------ | --------- | --- | ----- | -- |

该功能主要用于：

* 调试 Kafka 消息
* 查看系统产生的数据
* 排查数据异常

注意：

该功能仅用于 **调试用途**，不建议查看过多历史数据。

---

# 六、前端界面设计

Kafka 监控模块建议提供以下页面。

---

## 6.1 Kafka Dashboard

展示 Kafka 集群整体状态。

页面信息包括：

* Broker 数量
* Topic 数量
* Consumer Group 数量
* Kafka 状态

该页面用于快速了解 Kafka 运行情况。

---

## 6.2 Topic 管理页面

展示 Kafka Topic 列表。

表格字段：

| Topic | Partition | Replica |
| ----- | --------- | ------- |

用户可以：

* 查看 Topic 详情
* 查看 Topic 最近消息

---

## 6.3 Consumer 监控页面

展示 Consumer Group 状态。

字段包括：

| Consumer Group | Topic | Partition | Lag |
| -------------- | ----- | --------- | --- |

该页面主要用于查看：

* 是否存在消息堆积
* 哪个消费组消费异常

---

## 6.4 Topic 消息查看页面

该页面用于查看 Topic 最近消息。

展示表格：

| Offset | Key | Value | 时间 |
| ------ | --- | ----- | -- |

支持：

* 查看最近消息
* 分区筛选

---

# 七、权限控制

Kafka 监控模块属于 **运维工具模块**，需要限制访问权限。

建议仅开放给：

* 系统管理员
* 运维人员
* 开发人员

普通业务用户不允许访问。

---

# 八、系统安全限制

为了防止 Kafka 被误操作，需要增加以下限制：

1. 不允许删除 Topic
2. 不允许修改 Topic 配置
3. 不允许修改 Consumer Offset

Kafka 监控模块仅用于 **信息查看与调试**。

---

# 九、性能限制

为了避免对 Kafka 造成压力，需要限制：

* 最近消息查询条数（例如最多 50 条）
* Topic 列表分页
* Consumer Lag 查询频率限制

避免监控系统影响 Kafka 性能。

---

# 十、未来扩展能力

Kafka 监控模块未来可以扩展以下功能。

---

## 消息堆积告警

当 Consumer Lag 超过阈值时：

触发告警通知：

* 邮件
* 钉钉
* Webhook

用于提醒运维人员处理。

---

## Topic 消息统计

展示 Topic 的：

* 每秒消息量
* 消息增长趋势
* 历史消息量

用于系统容量评估。

---

## 消息调试工具

支持：

* 手动发送 Kafka 消息
* 模拟生产者

方便开发调试。

---

# 十一、模块接口前缀规范

Kafka 监控模块接口统一使用以下前缀：

```
/agent-backend/kafka-monitor
```

例如：

```
/agent-backend/kafka-monitor/topics
/agent-backend/kafka-monitor/consumer-groups
/agent-backend/kafka-monitor/messages
```

---

# 十二、总结

Kafka 监控模块提供以下能力：

* Kafka 集群状态监控
* Topic 信息查看
* Consumer Group 状态查看
* 消费 Lag 监控
* Topic 最近消息查看

该模块主要用于 **系统运维与消息调试**，帮助开发人员快速定位 Kafka 相关问题。

---

如果你愿意，我可以 **再帮你升级这个文档**，做成一个很多公司内部都会做的东西：

**Kafka Debug 平台设计文档**

会多出几个非常实用的能力：

* Kafka **消息重放**
* Kafka **指定 offset 重新消费**
* Kafka **手动生产消息**
* Kafka **死信队列查看**

这个在 **微服务系统里非常有价值**。
