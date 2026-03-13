# Easy标准智能体标准编写模块后端开发设计稿（可开发版本）

## 1. 文档目标

本文档将 [easy标准智能体标准编写方案文档.md](/Users/lfc/softwear/spring_ai_standard_agent/docs/easy标准智能体标准编写方案文档.md) 落成可直接进入开发的后端实施稿，覆盖：

1. 模块边界与分层设计
2. API 清单与请求响应契约
3. MySQL 表结构与字段规范
4. Graph 节点、状态机与执行流
5. Phase 1 最小可交付范围（MVP）

约束对齐当前项目：

1. 接口统一前缀：`/agent-backend`
2. ORM：`MyBatis-Plus`
3. 实体：`Lombok`
4. 数据库：`db_standard_agent`（MySQL 8+）
5. 异步任务：`Kafka`（与现有向量/解析任务风格一致）

---

## 2. 模块目标与边界

### 2.1 目标

输入一句需求（标准主题 + 行业），系统自动完成：

1. 标准结构规划（目录）
2. 章节生成（并行）
3. 规范校对（结构、编号、术语）
4. 文档编排（合并章节）
5. Word 导出（OSS 落盘）

### 2.2 边界

Phase 1 只实现“端到端可用主链路”：

1. 单次任务生成一个标准草案（不做多人协同编辑）
2. 导出单一 `docx`
3. 校对规则优先支持 GB/T 1.1 的核心规则（可扩展）
4. Tool 调用以“规则检索 + 行业检索 + 导出”为主

---

## 3. 分层与包结构（建议）

```text
com.easyai.standardagent
├── controller
│   └── StandardAuthoringController
├── service
│   ├── StandardAuthoringService
│   ├── StandardAuthoringTaskService
│   └── StandardAuthoringExportService
├── service.impl
├── repository
│   ├── StandardAuthorTaskRepository
│   ├── StandardAuthorSectionRepository
│   ├── StandardAuthorRuleRepository
│   ├── StandardAuthorTemplateRepository
│   ├── StandardAuthorReferenceRepository
│   └── StandardAuthorExportRepository
├── domain
│   ├── StandardAuthorTask
│   ├── StandardAuthorSection
│   ├── StandardAuthorRule
│   ├── StandardAuthorTemplate
│   ├── StandardAuthorReference
│   └── StandardAuthorExport
├── agent.standard
│   ├── StandardAuthoringGraphRunner
│   ├── node.PlanNode
│   ├── node.SectionWriteNode
│   ├── node.ReviewNode
│   ├── node.ComposeNode
│   └── node.ExportNode
├── dto.standard
├── vo.standard
└── tool.standard
    ├── StandardRuleSearchTool
    ├── IndustryStandardSearchTool
    └── WordExportTool
```

---

## 4. Graph 节点设计与状态流转

### 4.1 节点定义

1. `PlanNode`
   - 输入：主题、行业、标准类型
   - 输出：章节目录（JSON）
2. `SectionWriteNode`（并行）
   - 输入：章节定义 + 检索证据
   - 输出：章节正文（Markdown）
3. `ReviewNode`
   - 输入：目录 + 所有章节正文
   - 输出：校对报告 + 修正建议
4. `ComposeNode`
   - 输入：章节正文（最终版）
   - 输出：完整文稿（Markdown/JSON）
5. `ExportNode`
   - 输入：完整文稿
   - 输出：DOCX OSS 地址

### 4.2 任务状态机

任务状态（`t_standard_author_task.status`）：

1. `PENDING`：任务已入库，等待消费
2. `PLANNING`：目录规划中
3. `WRITING`：章节生成中
4. `REVIEWING`：校对中
5. `COMPOSING`：文稿编排中
6. `EXPORTING`：导出中
7. `SUCCESS`：完成
8. `FAILED`：失败
9. `CANCELED`：取消

```mermaid
flowchart TD
    A["PENDING"] --> B["PLANNING"]
    B --> C["WRITING"]
    C --> D["REVIEWING"]
    D --> E["COMPOSING"]
    E --> F["EXPORTING"]
    F --> G["SUCCESS"]
    B --> H["FAILED"]
    C --> H
    D --> H
    E --> H
    F --> H
    A --> I["CANCELED"]
    B --> I
    C --> I
```

### 4.3 执行模型

1. 接口提交任务时仅做参数校验与入库，立即返回 `taskNo`
2. 生产 Kafka 消息到 `agent.standard.authoring.task`
3. 消费者读取消息后执行 Graph
4. 每个节点结束后更新进度与 `current_node`
5. 失败写入 `error_message`，任务进入 `FAILED`

---

## 5. API 设计（/agent-backend）

鉴权统一：Bearer Token。  
返回统一：`ApiResponse<T>`。

## 5.1 新建并启动标准编写任务

- 方法：`POST`
- 路径：`/agent-backend/standard-authoring/tasks`

请求体：

```json
{
  "topic": "电动汽车充电设备能效标准",
  "industry": "电动汽车充电设备",
  "standardType": "能效标准",
  "conversationId": 1001,
  "fileIds": [10001, 10002],
  "mode": "AUTO",
  "autoExportWord": true
}
```

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_9A72F1",
    "status": "PENDING",
    "progressPercent": 0
  },
  "timestamp": "2026-03-11T13:20:00+08:00"
}
```

## 5.2 查询任务详情

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}`

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_9A72F1",
    "topic": "电动汽车充电设备能效标准",
    "industry": "电动汽车充电设备",
    "standardType": "能效标准",
    "status": "WRITING",
    "currentNode": "SectionWriteNode",
    "progressPercent": 42,
    "startedAt": "2026-03-11T13:20:02",
    "finishedAt": null,
    "errorMessage": null
  },
  "timestamp": "2026-03-11T13:20:10+08:00"
}
```

## 5.3 查询章节列表

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/sections`

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": [
    {
      "sectionNo": "1",
      "sectionTitle": "范围",
      "status": "SUCCESS",
      "wordCount": 186,
      "updatedAt": "2026-03-11T13:20:08"
    },
    {
      "sectionNo": "2",
      "sectionTitle": "规范性引用文件",
      "status": "RUNNING",
      "wordCount": 0,
      "updatedAt": "2026-03-11T13:20:09"
    }
  ],
  "timestamp": "2026-03-11T13:20:10+08:00"
}
```

## 5.4 查询章节详情

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/sections/{sectionNo}`

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_9A72F1",
    "sectionNo": "4",
    "sectionTitle": "技术要求",
    "status": "SUCCESS",
    "contentMd": "4 技术要求\\n\\n4.1 基本要求 ...",
    "references": [
      {
        "refType": "INDUSTRY",
        "refName": "GB/T xxxx-xxxx",
        "pageNo": 12,
        "score": 0.91
      }
    ]
  },
  "timestamp": "2026-03-11T13:21:00+08:00"
}
```

## 5.5 手动触发导出 Word

- 方法：`POST`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/export-word`

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_9A72F1",
    "exportStatus": "EXPORTING"
  },
  "timestamp": "2026-03-11T13:22:00+08:00"
}
```

## 5.6 查询导出结果

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/export`

响应体：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "taskNo": "STD_AUTH_20260311_9A72F1",
    "fileName": "电动汽车充电设备能效标准.docx",
    "ossUrl": "https://xxx.oss-cn-hangzhou.aliyuncs.com/standard/2026/03/11/STD_AUTH_20260311_9A72F1.docx",
    "fileSize": 182399,
    "status": "SUCCESS"
  },
  "timestamp": "2026-03-11T13:23:00+08:00"
}
```

## 5.7 任务进度 SSE（可选但建议）

- 方法：`GET`
- 路径：`/agent-backend/standard-authoring/tasks/{taskNo}/stream`
- 返回：`text/event-stream`
- 事件顺序：`start -> progress(多次) -> section(多次) -> end`
- 异常事件：`error`

事件说明（当前实现）：

1. `start`
   - 字段：`taskNo`、`message`
2. `progress`
   - 字段：`taskNo`、`status`、`currentNode`、`progressPercent`、`errorMessage`、`updatedAt`、`finishedAt`
3. `section`
   - 字段：`taskNo`、`total`、`success`、`running`、`failed`、`pending`
4. `end`
   - 字段：`taskNo`、`status`、`done=true`
5. `error`
   - 字段：`message`

---

## 6. 数据库设计（MySQL）

SQL 脚本文件：  
[05_create_standard_authoring_tables.sql](/Users/lfc/softwear/spring_ai_standard_agent/agent_backend/src/main/resources/sql/mysql/05_create_standard_authoring_tables.sql)

核心表：

1. `t_standard_author_rule`：规则知识（GB/T 1.1）
2. `t_standard_author_template`：章节模板
3. `t_standard_author_task`：任务主表
4. `t_standard_author_section`：章节结果表
5. `t_standard_author_reference`：引用证据表
6. `t_standard_author_export`：导出文件记录

字段规范：

1. 主键统一 `BIGINT UNSIGNED AUTO_INCREMENT`
2. 通用审计字段 `created_at / updated_at / is_deleted`
3. 任务唯一号 `task_no` 全局唯一
4. 章节唯一键 `(task_no, section_no)`

---

## 7. Tool 设计（后端内聚，不对外暴露）

1. `search_standard_rules`
   - 输入：`sectionKey/keyword`
   - 来源：`t_standard_author_rule`
2. `search_industry_standards`
   - 输入：`query/fileIds/topK`
   - 来源：既有文件向量索引 + 文件解析内容
3. `generate_word_document`
   - 输入：完整文稿 JSON
   - 输出：`ossUrl/fileSize`

---

## 8. 核心流程（开发可直接照此实现）

1. `POST /tasks` 创建任务，写入 `t_standard_author_task(PENDING)`
2. 发送 Kafka 消息（`taskNo`）
3. 消费端读取任务并加锁（防重复消费）
4. 执行 `PlanNode`，写入目录到 `outline_json`，状态改为 `PLANNING`
5. 执行章节并行生成，逐章写 `t_standard_author_section`，状态改为 `WRITING`
6. 汇总执行 `ReviewNode`，写 `review_report_json`，状态 `REVIEWING`
7. 执行 `ComposeNode` 生成完整稿，状态 `COMPOSING`
8. 执行 `ExportNode` 生成 docx 并上传 OSS，写 `t_standard_author_export`，状态 `EXPORTING`
9. 任务成功：`status=SUCCESS`，写 `finished_at`
10. 任一步失败：`status=FAILED`，写 `error_message`

---

## 9. 配置项（application.yml）

```yaml
agent:
  standard-authoring:
    enabled: true
    kafka-topic: agent.standard.authoring.task
    consumer-group: standard-agent-authoring-workers
    max-section-parallelism: 4
    default-top-k: 8
    section-timeout-seconds: 120
    task-timeout-seconds: 1800
    export:
      template-path: classpath:templates/standard_template.docx
      oss-prefix: standard/generated
```

---

## 10. Phase 1 可交付范围（MVP）

### 10.1 必交付

1. 任务创建、查询、章节查询、导出查询接口可用
2. Graph 主流程可跑通（规划 -> 章节 -> 校对 -> 编排 -> 导出）
3. 任务失败可见、错误可追踪
4. MySQL 六张表落库
5. Kafka 异步执行可用

### 10.2 暂不纳入 Phase 1

1. 章节手工编辑回写
2. 多版本草稿管理
3. 复杂协同审批流
4. 高阶重排模型与质量自动评分

---

## 11. 验收标准

1. 提交任务后 1 秒内返回 `taskNo`
2. 任务状态能从 `PENDING` 进入后续状态，不可长期卡死
3. 成功任务可查到章节内容与导出地址
4. 失败任务 `error_message` 非空且可定位到节点
5. 权限隔离：用户只能访问自己的任务

---

## 12. 开发顺序建议

1. 先落库（6 张表）与实体/Mapper
2. 再做任务接口与状态查询
3. 接入 Kafka 异步执行骨架
4. 按节点逐步接入 Plan/Write/Review/Compose/Export
5. 最后补充 SSE 与前端联调

---

（文档结束）
