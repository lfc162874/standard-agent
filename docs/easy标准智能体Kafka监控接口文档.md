# Easy标准智能体 - Kafka监控接口文档（前端联调版）

## 1. 文档说明

本文件用于前端直接联调 Kafka 监控模块接口。

- 统一接口前缀：`/agent-backend/kafka-monitor`
- 当前后端端口：`38888`
- 统一响应结构：`ApiResponse<T>`
- 监控模块仅支持只读查询，不提供任何写操作

---

## 2. 基础信息

### 2.1 Base URL

开发环境示例：

```text
http://localhost:38888
```

完整接口示例：

```text
GET http://localhost:38888/agent-backend/kafka-monitor/dashboard
GET http://localhost:38888/agent-backend/kafka-monitor/topics
GET http://localhost:38888/agent-backend/kafka-monitor/consumer-groups
```

### 2.2 认证与权限

所有 Kafka 监控接口均需要携带登录后的 `accessToken`：

```http
Content-Type: application/json
Authorization: Bearer <accessToken>
```

访问角色限制（后端可配置，默认）：

- `ADMIN`
- `OPS`
- `DEV`

### 2.3 统一响应结构

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {},
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

字段说明：

- `success`: 是否成功
- `code`: 业务码（成功固定 `0`）
- `message`: 业务信息
- `data`: 业务数据
- `timestamp`: 服务端响应时间

---

## 3. 接口详情

## 3.1 Kafka Dashboard 概览

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/dashboard`
- 鉴权：需要（Bearer Token）

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "clusterId": "h8dQ7a7XQsu_abc123",
    "status": "UP",
    "brokerCount": 3,
    "brokerAddresses": [
      "0@10.10.1.11:9092",
      "1@10.10.1.12:9092",
      "2@10.10.1.13:9092"
    ],
    "topicCount": 24,
    "consumerGroupCount": 11
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/kafka-monitor/dashboard' \
  -H 'Authorization: Bearer <accessToken>'
```

## 3.2 Topic 列表（分页）

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/topics`
- 鉴权：需要（Bearer Token）

Query 参数：

- `pageNo`: 页码，默认 `1`
- `pageSize`: 每页条数，默认 `20`
- `keyword`: 可选，按 Topic 名称模糊匹配

请求示例：

```text
GET /agent-backend/kafka-monitor/topics?pageNo=1&pageSize=20&keyword=agent
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "pageNo": 1,
    "pageSize": 20,
    "total": 2,
    "records": [
      {
        "topicName": "agent.vector.build.task",
        "partitionCount": 3,
        "replicationFactor": 2,
        "internalTopic": false
      },
      {
        "topicName": "agent.vector.result",
        "partitionCount": 3,
        "replicationFactor": 2,
        "internalTopic": false
      }
    ]
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -G 'http://localhost:38888/agent-backend/kafka-monitor/topics' \
  -H 'Authorization: Bearer <accessToken>' \
  --data-urlencode 'pageNo=1' \
  --data-urlencode 'pageSize=20' \
  --data-urlencode 'keyword=agent'
```

## 3.3 Topic 详情

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/topics/{topicName}`
- 鉴权：需要（Bearer Token）

请求示例：

```text
GET /agent-backend/kafka-monitor/topics/agent.vector.build.task
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "topicName": "agent.vector.build.task",
    "partitionCount": 2,
    "replicationFactor": 2,
    "internalTopic": false,
    "partitions": [
      {
        "partition": 0,
        "leaderId": 1,
        "leaderHost": "10.10.1.12",
        "leaderPort": 9092,
        "replicaNodeIds": [1, 2],
        "isrNodeIds": [1, 2]
      },
      {
        "partition": 1,
        "leaderId": 0,
        "leaderHost": "10.10.1.11",
        "leaderPort": 9092,
        "replicaNodeIds": [0, 2],
        "isrNodeIds": [0, 2]
      }
    ]
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -X GET 'http://localhost:38888/agent-backend/kafka-monitor/topics/agent.vector.build.task' \
  -H 'Authorization: Bearer <accessToken>'
```

## 3.4 Consumer Group 列表（分页）

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/consumer-groups`
- 鉴权：需要（Bearer Token）

Query 参数：

- `pageNo`: 页码，默认 `1`
- `pageSize`: 每页条数，默认 `20`
- `keyword`: 可选，按消费组名称模糊匹配

请求示例：

```text
GET /agent-backend/kafka-monitor/consumer-groups?pageNo=1&pageSize=20
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "pageNo": 1,
    "pageSize": 20,
    "total": 1,
    "records": [
      {
        "groupId": "standard-agent-vector-builders",
        "state": "STABLE",
        "topics": ["agent.vector.build.task"],
        "partitionCount": 3,
        "totalLag": 0
      }
    ]
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -G 'http://localhost:38888/agent-backend/kafka-monitor/consumer-groups' \
  -H 'Authorization: Bearer <accessToken>' \
  --data-urlencode 'pageNo=1' \
  --data-urlencode 'pageSize=20'
```

## 3.5 Consumer Group Lag 明细

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/consumer-groups/{groupId}/lags`
- 鉴权：需要（Bearer Token）

Query 参数：

- `topic`: 可选，仅查看指定 Topic 的 Lag

请求示例：

```text
GET /agent-backend/kafka-monitor/consumer-groups/standard-agent-vector-builders/lags
GET /agent-backend/kafka-monitor/consumer-groups/standard-agent-vector-builders/lags?topic=agent.vector.build.task
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "groupId": "standard-agent-vector-builders",
    "totalLag": 6,
    "records": [
      {
        "topic": "agent.vector.build.task",
        "partition": 0,
        "consumerOffset": 120,
        "latestOffset": 125,
        "lag": 5
      },
      {
        "topic": "agent.vector.build.task",
        "partition": 1,
        "consumerOffset": 80,
        "latestOffset": 81,
        "lag": 1
      }
    ]
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -G 'http://localhost:38888/agent-backend/kafka-monitor/consumer-groups/standard-agent-vector-builders/lags' \
  -H 'Authorization: Bearer <accessToken>' \
  --data-urlencode 'topic=agent.vector.build.task'
```

## 3.6 Topic 最近消息

- 方法：`GET`
- 路径：`/agent-backend/kafka-monitor/messages`
- 鉴权：需要（Bearer Token）

Query 参数：

- `topic`: 必填，Topic 名称
- `limit`: 可选，最近 N 条，默认 `20`，最大值由后端配置控制（默认 `50`）
- `partition`: 可选，分区号

请求示例：

```text
GET /agent-backend/kafka-monitor/messages?topic=agent.vector.build.task&limit=20
GET /agent-backend/kafka-monitor/messages?topic=agent.vector.build.task&partition=0&limit=10
```

成功响应示例：

```json
{
  "success": true,
  "code": "0",
  "message": "OK",
  "data": {
    "topic": "agent.vector.build.task",
    "partition": 0,
    "limit": 10,
    "returnedCount": 2,
    "records": [
      {
        "offset": 128,
        "partition": 0,
        "key": "META_SELECTIVE_9F8A5EBAA14D",
        "value": "{\"taskId\":7,\"taskType\":\"SELECTIVE_META\",\"sourceIds\":[\"257580\",\"7836968\"]}",
        "timestamp": "2026-03-05T12:24:48"
      },
      {
        "offset": 127,
        "partition": 0,
        "key": "META_SELECTIVE_A1B2C3D4E5F6",
        "value": "{\"taskId\":6,\"taskType\":\"SELECTIVE_META\",\"sourceIds\":[\"198166\"]}",
        "timestamp": "2026-03-05T12:20:10"
      }
    ]
  },
  "timestamp": "2026-03-05T12:55:00.000+08:00"
}
```

curl 示例：

```bash
curl -G 'http://localhost:38888/agent-backend/kafka-monitor/messages' \
  -H 'Authorization: Bearer <accessToken>' \
  --data-urlencode 'topic=agent.vector.build.task' \
  --data-urlencode 'limit=20'
```

---

## 4. 错误码与限制说明

错误码：

- `400`: 请求参数错误
- `401`: 未认证或认证已失效
- `403`: 无访问权限（角色不在监控白名单内）
- `1000`: 业务处理失败（如 Kafka 查询异常）
- `500`: 系统异常

性能与安全限制（默认）：

- Topic 列表强制分页，避免一次性拉取过多数据
- 最近消息最多查询 `50` 条（可通过配置调整）
- Lag 查询有最小时间间隔限制（默认 3 秒）
- 仅提供只读查询接口，不允许对 Topic/Offset 执行修改

---

## 5. 前端 Axios 示例（可直接改造）

```ts
import axios from "axios";

const http = axios.create({
  baseURL: "http://localhost:38888/agent-backend/kafka-monitor",
  timeout: 30000,
});

type ApiResponse<T> = {
  success: boolean;
  code: string;
  message: string;
  data: T;
  timestamp: string;
};

export const kafkaMonitorApi = {
  dashboard: (accessToken: string) =>
    http.get<ApiResponse<{
      clusterId: string;
      status: string;
      brokerCount: number;
      brokerAddresses: string[];
      topicCount: number;
      consumerGroupCount: number;
    }>>("/dashboard", {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  topics: (accessToken: string, params: { pageNo?: number; pageSize?: number; keyword?: string }) =>
    http.get<ApiResponse<{
      pageNo: number;
      pageSize: number;
      total: number;
      records: Array<{
        topicName: string;
        partitionCount: number;
        replicationFactor: number;
        internalTopic: boolean;
      }>;
    }>>("/topics", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params,
    }),

  topicDetail: (accessToken: string, topicName: string) =>
    http.get<ApiResponse<any>>(`/topics/${encodeURIComponent(topicName)}`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    }),

  consumerGroups: (accessToken: string, params: { pageNo?: number; pageSize?: number; keyword?: string }) =>
    http.get<ApiResponse<any>>("/consumer-groups", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params,
    }),

  consumerGroupLags: (accessToken: string, groupId: string, topic?: string) =>
    http.get<ApiResponse<any>>(`/consumer-groups/${encodeURIComponent(groupId)}/lags`, {
      headers: { Authorization: `Bearer ${accessToken}` },
      params: topic ? { topic } : undefined,
    }),

  recentMessages: (
    accessToken: string,
    params: { topic: string; limit?: number; partition?: number }
  ) =>
    http.get<ApiResponse<any>>("/messages", {
      headers: { Authorization: `Bearer ${accessToken}` },
      params,
    }),
};
```
