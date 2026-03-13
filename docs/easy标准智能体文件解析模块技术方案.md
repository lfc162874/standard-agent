

# 标准智能体系统

# 文件解析模块技术方案（GLM-OCR版）

## 一、模块概述

文件解析模块用于对用户上传的文件进行自动识别与解析，并提取可用于 AI 分析与 RAG 检索的文本数据。

本模块是 **标准智能体系统的重要数据入口**，负责：

* 文件上传
* 文件存储
* OCR解析
* 文档结构识别
* 内容入库
* RAG知识库构建

解析能力基于 **GLM-OCR 模型实现。
该模型支持复杂文档解析，包括文本、表格、图片等内容结构，并能够输出结构化信息。 ([智谱AI开放文档][1])

---

# 二、支持文件类型

当前版本支持：

| 文件类型      | 说明   |
| --------- | ---- |
| PDF       | 标准文件 |
| JPG / PNG | 扫描件  |
| 截图图片      | 标准截图 |

后续扩展：

| 文件类型  |
| ----- |
| Word  |
| Excel |
| HTML  |

GLM-OCR支持：

* PDF
* 图片（JPG / PNG）
* 最大PDF 100页
* 单文件 ≤ 50MB ([智谱AI开放文档][1])

---

# 三、系统架构

文件处理流程：

```
用户上传文件
       │
       ▼
文件存储（阿里云OSS）
       │
       ▼
解析任务入队
       │
       ▼
GLM-OCR解析
       │
       ▼
文档结构化处理
       │
       ▼
内容入库
       │
       ▼
RAG向量化
```

---

# 四、文件存储设计

所有文件统一存储到：

Alibaba Cloud Object Storage Service（OSS）

存储路径规范：

```
/agent-file/{year}/{month}/{fileId}.pdf
```

示例：

```
/agent-file/2026/03/std_123456.pdf
```

数据库表：

```
agent_file
```

字段：

| 字段           | 说明    |
| ------------ | ----- |
| id           | 文件ID  |
| file_name    | 文件名   |
| file_type    | 文件类型  |
| oss_url      | OSS地址 |
| file_size    | 文件大小  |
| upload_user  | 上传人   |
| upload_time  | 上传时间  |
| parse_status | 解析状态  |

解析状态：

```
0 未解析
1 解析中
2 解析成功
3 解析失败
```

---

# 五、GLM-OCR解析流程

调用接口：

```
POST
https://open.bigmodel.cn/api/paas/v4/layout_parsing
```

请求参数：

```
{
  "model": "glm-ocr",
  "file": "oss_file_url"
}
```

返回数据包含：

| 字段             | 说明           |
| -------------- | ------------ |
| md_results     | Markdown格式内容 |
| layout_details | 版面结构信息       |
| content        | 文本内容         |

示例：

```
{
  "id": "task_xxx",
  "md_results": "# 标准名称\n\n1 范围\n...",
  "layout_details":[
     {
       "label":"text",
       "content":"这是文本内容"
     }
  ]
}
```

解析内容支持：

* 文本
* 表格
* 图片
* 标题结构

并可直接输出 **Markdown文档结构**。 ([智谱AI开放文档][2])

---

# 六、OCR结果存储设计

解析结果需要分为 **三层存储**。

## 1 原始解析结果

表：

```
agent_file_parse_result
```

字段：

| 字段           | 说明         |
| ------------ | ---------- |
| file_id      | 文件ID       |
| parse_engine | 解析引擎       |
| parse_json   | OCR原始JSON  |
| md_content   | Markdown文本 |
| page_count   | 页数         |
| parse_time   | 解析时间       |

说明：

* 保留完整 OCR 结果
* 便于重新解析

---

## 2 文档结构内容

表：

```
agent_file_content
```

字段：

| 字段           | 说明     |
| ------------ | ------ |
| id           | 主键     |
| file_id      | 文件ID   |
| page_no      | 页码     |
| content_type | 内容类型   |
| content_text | 文本     |
| content_json | 结构JSON |

内容类型：

```
title
paragraph
table
image
formula
```

示例：

| page | type      | content   |
| ---- | --------- | --------- |
| 1    | title     | 1 范围      |
| 1    | paragraph | 本标准规定了... |

---

## 3 RAG文本分块

为了构建 RAG，需要将文档拆分为 **语义文本块**。

表：

```
agent_vector_chunk
```

字段：

| 字段         | 说明   |
| ---------- | ---- |
| id         | 主键   |
| file_id    | 文件ID |
| chunk_text | 文本内容 |
| page_no    | 页码   |
| vector_id  | 向量ID |

文本示例：

```
1 范围
本标准规定了轿车轮胎...
```

---

# 七、向量库写入

向量库使用：

Elasticsearch

写入流程：

```
解析文本
   ↓
文本分块
   ↓
Embedding
   ↓
写入ES向量索引
```

索引：

```
standard_file_vector_index
```

字段：

| 字段         | 说明   |
| ---------- | ---- |
| file_id    | 文件ID |
| chunk_text | 文本   |
| vector     | 向量   |
| page_no    | 页码   |

---

# 八、解析任务机制

文件解析采用 **异步任务机制**。

流程：

```
文件上传
   ↓
任务入队
   ↓
OCR Worker解析
   ↓
保存解析结果
   ↓
构建RAG
```

推荐使用：

```
Kafka
```

任务Topic：

```
file_parse_topic
```

---

# 九、AI能力支持

解析后的数据可用于：

| 功能     | 说明       |
| ------ | -------- |
| 标准内容问答 | AI根据文档回答 |
| 标准比对   | 多个标准差异分析 |
| 标准编写辅助 | AI生成标准草案 |
| RAG知识库 | 语义检索     |

---

# 十、模块目录结构

后端模块：

```
agent-file
```

目录：

```
controller
service
service.impl
repository
model
dto
vo
task
ocr
parser
vector
```

关键组件：

```
FileUploadService
FileParseService
GlmOcrService
FileContentParser
VectorBuildService
```

---

# 十一、未来扩展能力

未来支持：

| 能力      | 说明    |
| ------- | ----- |
| Word解析  | docx  |
| Excel解析 | xls   |
| 图片识别    | jpg   |
| 公式识别    | latex |
| 表格结构化   | HTML  |

---

# 十二、总结

文件解析模块通过 **GLM-OCR + 文档结构解析 + RAG向量库**，实现以下能力：

* 文档自动解析
* 标准内容提取
* 表格结构识别
* 文档知识库构建
* AI标准分析能力

---

# 十三、文件维护模块（新增需求）

为提升“上传-解析-向量化”全过程可观测性，新增 **文件维护模块**，作为文件解析模块的管理子能力。

## 13.1 目标

面向前端管理页提供统一维护能力：

* 文件增删改查
* 解析状态可视化
* 向量状态可视化
* 结构化元数据查看
* OCR解析结果查看

## 13.2 能力范围

### 1) 文件管理

* 上传文件（仅上传，不自动解析）
* 文件重命名
* 单文件删除（逻辑删除）
* 批量删除（逻辑删除）
* 文件分页查询
* 文件详情查询

### 2) 状态管理

解析状态 `parse_status`：

* `0` 未解析
* `1` 解析中
* `2` 解析成功
* `3` 解析失败

向量状态（派生状态）：

* `PENDING` 待构建
* `BUILDING` 构建中
* `READY` 构建成功
* `EMPTY` 无可构建向量
* `FAILED` 构建失败

### 3) 元数据查看

* 查看 OCR 原始结果摘要（`parse_json` 预览）
* 查看 Markdown 解析结果（`md_content`）
* 分页查看结构化内容（`agent_file_content`）
* 查看统计信息：内容块数量、向量块数量

## 13.3 数据一致性

文件删除时要求：

1. `agent_file` 逻辑删除
2. `agent_file_parse_result` 逻辑删除
3. `agent_file_content` 逻辑删除
4. `agent_vector_chunk` 逻辑删除
5. 尝试清理 ES 对应 `source_id=file_id` 的向量文档

## 13.4 接口建议（前缀 `/agent-backend/file`）

* `PUT /{fileId}/name` 文件重命名
* `DELETE /{fileId}` 删除文件
* `POST /batch-delete` 批量删除
* `GET /{fileId}/metadata` 查看解析元数据详情
* `GET /{fileId}/contents` 分页查看结构化元数据

说明：

* 该模块与“上传接口 / 解析触发接口”解耦。
* 上传与解析必须分离，避免上传瞬时阻塞或误触发解析。
