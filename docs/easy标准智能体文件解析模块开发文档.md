# Easy标准智能体 - 文件解析模块开发文档（GLM-OCR版）

## 1. 模块目标

按《easy标准智能体文件解析模块技术方案》实现文件解析数据入口能力，覆盖以下流程：

1. 用户上传文件（PDF/JPG/JPEG/PNG）。
2. 文件存储（默认阿里云 OSS，可回退 local 联调）。
3. 手动触发解析任务异步投递（Kafka）。
4. GLM OCR 解析。
5. 结构化内容入库。
6. 文本分块 + Embedding + ES 向量入库。

---

## 2. 数据库与脚本

数据库名固定：

```text
db_standard_agent
```

已提供 SQL 文件：

1. 一体化初始化（建库 + 全量建表）  
`agent_backend/src/main/resources/sql/mysql/00_init_db_standard_agent.sql`
2. 全量建表（不建库）  
`agent_backend/src/main/resources/sql/mysql/02_create_tables.sql`
3. 文件解析模块增量建表（仅本模块 4 张表）  
`agent_backend/src/main/resources/sql/mysql/03_create_file_parse_tables.sql`

文件解析模块表：

1. `agent_file`：文件主记录
2. `agent_file_parse_result`：OCR 原始结果 + Markdown
3. `agent_file_content`：结构化内容（标题/段落/表格等）
4. `agent_vector_chunk`：RAG 向量分块记录

---

## 3. 关键配置

配置文件：`agent_backend/src/main/resources/application.yml`

### 3.1 上传大小

```yaml
spring:
  servlet:
    multipart:
      max-file-size: 50MB
      max-request-size: 55MB
```

### 3.2 文件解析模块配置

```yaml
agent:
  file:
    enabled: true
    max-file-size: 52428800
    allowed-extensions: [pdf, jpg, jpeg, png]
    storage:
      provider: oss
      local-base-dir: /tmp/standard-agent-file-storage
      endpoint: ${OSS_ENDPOINT}
      bucket-name: ${OSS_BUCKET_NAME}
      access-key-id: ${OSS_ACCESS_KEY_ID}
      access-key-secret: ${OSS_ACCESS_KEY_SECRET}
      security-token: ${OSS_SECURITY_TOKEN:}
      public-url-prefix: ${OSS_PUBLIC_URL_PREFIX:}
      object-prefix: /agent-file
    ocr:
      base-url: https://open.bigmodel.cn/api/paas/v4
      model: glm-ocr
      api-key: ${GLM_OCR_API_KEY:}
      timeout-ms: 45000
      mock-enabled: false
    queue:
      topic: file_parse_topic
      group-id: standard-agent-file-parsers
      consumer-enabled: true
    vector:
      index-name: standard_file_vector_index
```

说明：

1. 生产环境建议使用 OSS，确保 `oss_url` 为公网可访问地址。
2. 若用 `provider=local`，建议同时开启 `mock-enabled=true` 做本地联调。
3. 向量存储复用现有 `agent.vector.*` 配置（ES、embedding、批量参数等）。
4. GLM-OCR 调用已改为官方 Java SDK（`ZhipuAiClient`）方式，参数与官方示例一致（`model` + `file`）。

---

## 4. 异步任务链路

### 4.1 生产端

接口 `POST /agent-backend/file/upload` 成功后：

1. 落库 `agent_file`（`parse_status=0`）。
2. 保存文件并回填 `oss_url`。

接口 `POST /agent-backend/file/{fileId}/parse/start` 调用后：

1. 生成新的 `parse_task_no`。
2. 重置状态为 `parse_status=0`（等待消费）。
3. 事务提交后投递 Kafka 消息到 `file_parse_topic`。

### 4.2 消费端

消费者：`FileParseTaskKafkaConsumer`

监听到消息后执行 `FileParseService.consumeParseTaskMessage`，流程为：

1. 状态置为解析中（`parse_status=1`）。
2. 调用 GLM OCR。
3. 保存 `agent_file_parse_result`。
4. 解析并保存 `agent_file_content`。
5. 分块、向量化、写入 ES + `agent_vector_chunk`。
6. 成功则置 `parse_status=2`，失败置 `parse_status=3` 并记录 `parse_error`。

---

## 5. 接口实现位置

1. Controller：`agent_backend/src/main/java/com/easyai/standardagent/controller/FileParseController.java`
2. Service：`agent_backend/src/main/java/com/easyai/standardagent/service/impl/FileParseServiceImpl.java`
3. Kafka消费者：`agent_backend/src/main/java/com/easyai/standardagent/fileparse/FileParseTaskKafkaConsumer.java`
4. OCR实现：`agent_backend/src/main/java/com/easyai/standardagent/fileparse/GlmOcrServiceImpl.java`
5. 内容解析器：`agent_backend/src/main/java/com/easyai/standardagent/fileparse/FileContentParser.java`

---

## 6. 开发执行步骤

1. 执行建库建表 SQL（至少执行 `03_create_file_parse_tables.sql`）。
2. 配置 `application.yml` 中 `agent.file.*`、`spring.kafka.*`、`agent.vector.*`。
3. 若使用真实 OCR，配置 `GLM_OCR_API_KEY`，并保证文件 URL 可公网访问。
4. 配置 OSS 参数：`OSS_ENDPOINT`、`OSS_BUCKET_NAME`、`OSS_ACCESS_KEY_ID`、`OSS_ACCESS_KEY_SECRET`。
5. 确保 Kafka 存在 `file_parse_topic`（系统会尝试自动创建；若集群禁用自动建 Topic，请手工创建）。
6. 启动服务：

```bash
cd agent_backend
mvn spring-boot:run
```

7. 上传文件后，调用 `POST /agent-backend/file/{fileId}/parse/start` 触发解析。
8. 轮询分页/详情接口观察状态从 `0 -> 1 -> 2/3`。
9. 解析成功后在 ES 索引 `standard_file_vector_index` 验证写入结果。

---

## 7. 验证清单

1. 上传非法后缀时返回参数错误。
2. 上传超限文件时返回大小限制错误。
3. 不触发 `/parse/start` 时，状态应保持 `未解析`；触发后应进入 `解析中/成功`。
4. OCR 成功后，`agent_file_parse_result` 与 `agent_file_content` 有对应记录。
5. 向量化成功后，`agent_vector_chunk` 与 ES 中 `source_type=FILE` 文档数量一致。

---

## 8. 常见问题

1. 报错“GLM OCR API Key 未配置”：补充 `agent.file.ocr.api-key`。
2. 报错“文件地址不可被GLM访问”：当前为 `local://` 或 `file://`，请改为公网 URL 或启用 mock。
3. 任务长期未执行：检查 `agent.file.queue.topic/group-id` 与 Kafka 消费者启动日志。
4. 向量入库失败：检查 `agent.vector.store=elasticsearch`、ES 可用性、embedding 模型配置。

---

## 9. 文件维护模块（新增）

为提升文件生命周期管理能力，已在同一模块中补充“文件维护”接口。

### 9.1 已实现能力

1. 文件重命名：`PUT /agent-backend/file/{fileId}/name`
2. 单文件删除（逻辑删除）：`DELETE /agent-backend/file/{fileId}`
3. 批量删除（逻辑删除）：`POST /agent-backend/file/batch-delete`
4. 元数据详情：`GET /agent-backend/file/{fileId}/metadata`
5. 结构化内容分页：`GET /agent-backend/file/{fileId}/contents`

### 9.2 状态字段说明

文件详情与列表新增以下字段：

1. `parseStatusName`：解析状态名称
2. `vectorStatus`：向量状态编码
3. `vectorStatusName`：向量状态名称
4. `vectorChunkCount`：向量分块数量
5. `contentBlockCount`：结构化内容块数量

### 9.3 删除策略

删除操作采用逻辑删除，并级联标记关联数据：

1. `agent_file`
2. `agent_file_parse_result`
3. `agent_file_content`
4. `agent_vector_chunk`

同时尝试清理 ES 文件向量数据（`source_id=fileId`）。
