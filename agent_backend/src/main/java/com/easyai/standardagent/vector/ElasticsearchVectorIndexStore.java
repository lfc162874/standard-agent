package com.easyai.standardagent.vector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.util.EntityUtils;
import org.elasticsearch.action.admin.indices.alias.IndicesAliasesRequest;
import org.elasticsearch.action.admin.indices.alias.get.GetAliasesRequest;
import org.elasticsearch.action.support.master.AcknowledgedResponse;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.ResponseException;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.core.CountRequest;
import org.elasticsearch.client.core.CountResponse;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.cluster.metadata.AliasMetadata;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.index.reindex.DeleteByQueryRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Elasticsearch 向量索引存储实现。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agent.vector", name = "store", havingValue = "elasticsearch")
public class ElasticsearchVectorIndexStore implements VectorIndexStore {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    /**
     * 记录“检索阶段发现不存在”的索引/别名，避免每次请求重复打印 WARN。
     */
    private final Set<String> missingSearchIndexCache = ConcurrentHashMap.newKeySet();
    private final RestHighLevelClient client;
    private final VectorProperties vectorProperties;

    public ElasticsearchVectorIndexStore(RestHighLevelClient client, VectorProperties vectorProperties) {
        this.client = client;
        this.vectorProperties = vectorProperties;
    }

    @Override
    public String storeType() {
        return "elasticsearch";
    }

    @Override
    public void ensureIndex(String indexName, int dims) {
        try {
            GetIndexRequest getIndexRequest = new GetIndexRequest(indexName);
            boolean exists = client.indices().exists(getIndexRequest, RequestOptions.DEFAULT);
            if (exists) {
                return;
            }

            CreateIndexRequest createIndexRequest = new CreateIndexRequest(indexName);
            createIndexRequest.mapping(buildMapping(dims));
            client.indices().create(createIndexRequest, RequestOptions.DEFAULT);
            log.info("向量索引创建成功。index={}, dims={}", indexName, dims);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "创建向量索引失败: " + ex.getMessage());
        }
    }

    @Override
    public void upsert(String indexName, List<VectorChunkDocument> documents) {
        if (CollectionUtils.isEmpty(documents)) {
            return;
        }
        List<BulkOperationPayload> payloads = new ArrayList<>();

        for (VectorChunkDocument doc : documents) {
            if (doc == null || !StringUtils.hasText(doc.getDocId())) {
                continue;
            }
            Map<String, Object> source = new HashMap<>();
            source.put("doc_id", doc.getDocId());
            source.put("source_type", doc.getSourceType());
            source.put("source_id", doc.getSourceId());
            source.put("chunk_index", doc.getChunkIndex());
            source.put("title", doc.getTitle());
            source.put("content", doc.getContent());
            source.put("vector", toFloatList(doc.getVector()));
            source.put("updated_at", formatDateTime(doc.getUpdatedAt()));

            payloads.add(new BulkOperationPayload(doc.getDocId(), source));
        }

        if (payloads.isEmpty()) {
            return;
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "【ES写入-步骤1/2】准备bulk写入。indexName={}, 文档数={}, 含义=即将调用ES _bulk接口",
                indexName, payloads.size()
            );
        }
        try {
            executeBulkByLowLevel(indexName, payloads);
            if (log.isDebugEnabled()) {
                log.debug(
                    "【ES写入-步骤2/2】bulk写入成功。indexName={}, 文档数={}, 含义=本批次文档已写入ES",
                    indexName, payloads.size()
                );
            }
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Elasticsearch bulk 写入失败: " + ex.getMessage());
        }
    }

    @Override
    public void deleteBySourceId(String indexName, String sourceId) {
        if (!StringUtils.hasText(sourceId)) {
            return;
        }

        DeleteByQueryRequest request = new DeleteByQueryRequest(indexName);
        request.setQuery(QueryBuilders.termQuery("source_id", sourceId));
        request.setConflicts("proceed");

        try {
            client.deleteByQuery(request, RequestOptions.DEFAULT);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "删除旧向量失败: " + ex.getMessage());
        }
    }

    @Override
    public List<VectorSearchHit> search(String indexName, float[] queryVector, int topK) {
        return search(indexName, queryVector, topK, null, null);
    }

    @Override
    public List<VectorSearchHit> search(String indexName,
                                        float[] queryVector,
                                        int topK,
                                        String sourceType,
                                        List<String> sourceIds) {
        if (!StringUtils.hasText(indexName) || queryVector == null || queryVector.length == 0 || topK <= 0) {
            return List.of();
        }
        List<String> normalizedSourceIds = normalizeSourceIds(sourceIds);
        if (!CollectionUtils.isEmpty(sourceIds) && normalizedSourceIds.isEmpty()) {
            return List.of();
        }
        boolean preferKnn = isKnnHnswMode();
        return executeSearch(indexName, queryVector, topK, preferKnn, false, sourceType, normalizedSourceIds);
    }

    /**
     * 执行向量检索：
     * 1. 优先按配置选择 KNN(HNSW) 或 script_score。
     * 2. 若 KNN 查询失败且允许回退，则自动降级为 script_score，保证可用性。
     */
    private List<VectorSearchHit> executeSearch(String indexName,
                                                float[] queryVector,
                                                int topK,
                                                boolean useKnn,
                                                boolean fallbackAttempted,
                                                String sourceType,
                                                List<String> sourceIds) {
        Request request = new Request("POST", "/" + indexName + "/_search");
        request.addParameter("track_total_hits", "false");
        request.addParameter("timeout", "8s");
        try {
            request.setJsonEntity(useKnn
                ? buildKnnSearchBody(queryVector, topK, sourceType, sourceIds)
                : buildVectorSearchBody(queryVector, topK, sourceType, sourceIds));
            Response response = client.getLowLevelClient().performRequest(request);
            if (response.getEntity() == null) {
                return List.of();
            }
            String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            // 检索成功后清理“缺失索引缓存”，支持运行中修复别名后自动恢复日志级别。
            missingSearchIndexCache.remove(indexName);
            return parseVectorSearchHits(body, topK);
        } catch (ResponseException ex) {
            int statusCode = ex.getResponse() == null || ex.getResponse().getStatusLine() == null
                ? 0
                : ex.getResponse().getStatusLine().getStatusCode();
            if (statusCode == 404) {
                if (missingSearchIndexCache.add(indexName)) {
                    log.warn("向量检索索引不存在或别名未指向有效索引。index={}", indexName);
                } else if (log.isDebugEnabled()) {
                    log.debug("向量检索索引仍不可用（已告警过）。index={}", indexName);
                }
                return List.of();
            }
            if (useKnn && !fallbackAttempted && shouldFallbackToScriptScore()) {
                log.warn("KNN(HNSW) 检索失败，已自动回退 script_score。index={}, status={}, reason={}",
                    indexName, statusCode, ex.getMessage());
                return executeSearch(indexName, queryVector, topK, false, true, sourceType, sourceIds);
            }
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "向量检索失败: " + ex.getMessage());
        } catch (IOException ex) {
            if (useKnn && !fallbackAttempted && shouldFallbackToScriptScore()) {
                log.warn("KNN(HNSW) 检索IO失败，已自动回退 script_score。index={}, reason={}",
                    indexName, ex.getMessage());
                return executeSearch(indexName, queryVector, topK, false, true, sourceType, sourceIds);
            }
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "向量检索失败: " + ex.getMessage());
        }
    }

    @Override
    public long count(String indexName) {
        CountRequest request = new CountRequest(indexName);
        try {
            CountResponse response = client.count(request, RequestOptions.DEFAULT);
            return response.getCount();
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "查询向量文档数量失败: " + ex.getMessage());
        }
    }

    @Override
    public void switchAlias(String aliasName, String indexName) {
        try {
            IndicesAliasesRequest aliasesRequest = new IndicesAliasesRequest();
            removeExistingAlias(aliasesRequest, aliasName);
            aliasesRequest.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.ADD)
                .index(indexName)
                .alias(aliasName));
            AcknowledgedResponse response = client.indices().updateAliases(aliasesRequest, RequestOptions.DEFAULT);
            if (!response.isAcknowledged()) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Elasticsearch 别名切换未被确认");
            }
            log.info("Elasticsearch 别名切换成功。alias={}, index={}", aliasName, indexName);
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "切换索引别名失败: " + ex.getMessage());
        }
    }

    private void removeExistingAlias(IndicesAliasesRequest aliasesRequest, String aliasName) throws IOException {
        GetAliasesRequest getAliasesRequest = new GetAliasesRequest(aliasName);
        boolean aliasExists = client.indices().existsAlias(getAliasesRequest, RequestOptions.DEFAULT);
        if (!aliasExists) {
            return;
        }
        Map<String, Set<AliasMetadata>> aliasMap = client.indices().getAlias(getAliasesRequest, RequestOptions.DEFAULT).getAliases();
        for (Map.Entry<String, Set<AliasMetadata>> entry : aliasMap.entrySet()) {
            aliasesRequest.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.REMOVE)
                .index(entry.getKey())
                .alias(aliasName));
        }
    }

    private Map<String, Object> buildMapping(int dims) {
        Map<String, Object> vector = new HashMap<>();
        vector.put("type", "dense_vector");
        vector.put("dims", dims);
        vector.put("index", true);
        vector.put("similarity", "cosine");

        Map<String, Object> properties = new HashMap<>();
        properties.put("doc_id", Map.of("type", "keyword"));
        properties.put("source_type", Map.of("type", "keyword"));
        properties.put("source_id", Map.of("type", "keyword"));
        properties.put("chunk_index", Map.of("type", "integer"));
        properties.put("title", Map.of("type", "text"));
        properties.put("content", Map.of("type", "text"));
        properties.put("updated_at", Map.of("type", "date"));
        properties.put("vector", vector);

        return Map.of("properties", properties);
    }

    private List<Float> toFloatList(float[] vector) {
        if (vector == null) {
            return List.of();
        }
        Float[] boxed = new Float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            boxed[i] = vector[i];
        }
        return List.of(boxed);
    }

    private String formatDateTime(LocalDateTime time) {
        return time == null ? null : time.toString();
    }

    String buildVectorSearchBody(float[] queryVector,
                                 int topK,
                                 String sourceType,
                                 List<String> sourceIds) throws JsonProcessingException {
        Map<String, Object> body = new HashMap<>();
        body.put("size", topK);
        body.put("_source", List.of("doc_id", "source_type", "source_id", "chunk_index", "title", "content"));
        Map<String, Object> queryFilter = buildQueryFilter(sourceType, sourceIds);
        if (queryFilter == null) {
            queryFilter = Map.of("match_all", Map.of());
        }
        body.put("query", Map.of(
            "script_score", Map.of(
                "query", queryFilter,
                "script", Map.of(
                    "source", "cosineSimilarity(params.query_vector, 'vector') + 1.0",
                    "params", Map.of("query_vector", toFloatList(queryVector))
                )
            )
        ));
        return OBJECT_MAPPER.writeValueAsString(body);
    }

    /**
     * 构建 KNN(HNSW) 查询 DSL。
     * 在 dense_vector(index=true) 的前提下，该写法走 ANN 检索路径。
     */
    String buildKnnSearchBody(float[] queryVector,
                              int topK,
                              String sourceType,
                              List<String> sourceIds) throws JsonProcessingException {
        int numCandidates = Math.max(topK, Math.max(20, vectorProperties.getSearch().getNumCandidates()));
        Map<String, Object> body = new HashMap<>();
        body.put("size", topK);
        body.put("_source", List.of("doc_id", "source_type", "source_id", "chunk_index", "title", "content"));
        Map<String, Object> knn = new LinkedHashMap<>();
        knn.put("field", "vector");
        knn.put("query_vector", toFloatList(queryVector));
        knn.put("k", topK);
        knn.put("num_candidates", numCandidates);
        Map<String, Object> filterQuery = buildQueryFilter(sourceType, sourceIds);
        if (filterQuery != null) {
            knn.put("filter", filterQuery);
        }
        body.put("knn", knn);
        return OBJECT_MAPPER.writeValueAsString(body);
    }

    private Map<String, Object> buildQueryFilter(String sourceType, List<String> sourceIds) {
        List<Map<String, Object>> filters = new ArrayList<>();
        if (StringUtils.hasText(sourceType)) {
            filters.add(Map.of("term", Map.of("source_type", sourceType.trim().toUpperCase(Locale.ROOT))));
        }
        List<String> normalizedSourceIds = normalizeSourceIds(sourceIds);
        if (!normalizedSourceIds.isEmpty()) {
            filters.add(Map.of("terms", Map.of("source_id", normalizedSourceIds)));
        }
        if (filters.isEmpty()) {
            return null;
        }
        return Map.of("bool", Map.of("filter", filters));
    }

    private List<String> normalizeSourceIds(List<String> sourceIds) {
        if (CollectionUtils.isEmpty(sourceIds)) {
            return List.of();
        }
        return sourceIds.stream()
            .filter(StringUtils::hasText)
            .map(String::trim)
            .distinct()
            .toList();
    }

    private boolean isKnnHnswMode() {
        String mode = vectorProperties.getSearch().getMode();
        return "knn_hnsw".equalsIgnoreCase(mode);
    }

    private boolean shouldFallbackToScriptScore() {
        return vectorProperties.getSearch().isFallbackToScriptScore();
    }

    private List<VectorSearchHit> parseVectorSearchHits(String body, int topK) throws JsonProcessingException {
        JsonNode root = OBJECT_MAPPER.readTree(body);
        JsonNode hits = root.path("hits").path("hits");
        if (!hits.isArray()) {
            return List.of();
        }

        List<VectorSearchHit> result = new ArrayList<>();
        for (JsonNode hit : hits) {
            JsonNode source = hit.path("_source");
            if (source.isMissingNode() || source.isNull()) {
                continue;
            }
            result.add(new VectorSearchHit(
                source.path("doc_id").asText(null),
                source.path("source_type").asText(null),
                source.path("source_id").asText(null),
                source.path("chunk_index").isMissingNode() ? null : source.path("chunk_index").asInt(),
                source.path("title").asText(null),
                source.path("content").asText(null),
                hit.path("_score").isMissingNode() ? null : hit.path("_score").asDouble()
            ));
        }

        return result.stream()
            .sorted(Comparator.comparing(VectorSearchHit::score, Comparator.nullsLast(Double::compareTo)).reversed())
            .limit(topK)
            .toList();
    }

    /**
     * 使用低级客户端执行 bulk，避免 HLRC 在高版本 ES/OpenSearch 场景下的响应反序列化兼容问题。
     */
    private void executeBulkByLowLevel(String indexName, List<BulkOperationPayload> payloads) throws IOException {
        String ndjson = buildBulkNdjson(indexName, payloads);
        Request request = new Request("POST", "/_bulk");
        request.addParameter("timeout", "1m");
        request.setEntity(new StringEntity(ndjson,
            ContentType.create("application/x-ndjson", StandardCharsets.UTF_8)));

        Response response = client.getLowLevelClient().performRequest(request);
        if (response.getEntity() == null) {
            throw new IOException("Elasticsearch bulk 返回空响应");
        }
        String responseBody = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        JsonNode root = OBJECT_MAPPER.readTree(responseBody);
        if (!root.path("errors").asBoolean(false)) {
            return;
        }

        String firstFailures = extractFirstFailures(root);
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Elasticsearch bulk 写入存在失败项: " + firstFailures);
    }

    private String buildBulkNdjson(String indexName, List<BulkOperationPayload> payloads) throws JsonProcessingException {
        StringBuilder builder = new StringBuilder(payloads.size() * 128);
        for (BulkOperationPayload payload : payloads) {
            Map<String, Object> meta = Map.of("index", Map.of("_index", indexName, "_id", payload.docId()));
            builder.append(OBJECT_MAPPER.writeValueAsString(meta)).append('\n');
            builder.append(OBJECT_MAPPER.writeValueAsString(payload.source())).append('\n');
        }
        return builder.toString();
    }

    private String extractFirstFailures(JsonNode root) {
        JsonNode items = root.path("items");
        if (!items.isArray()) {
            return "未能解析失败明细";
        }
        List<String> failures = new ArrayList<>();
        for (JsonNode item : items) {
            JsonNode action = item.path("index");
            if (action.isMissingNode()) {
                action = item.path("create");
            }
            if (action.isMissingNode()) {
                continue;
            }
            JsonNode error = action.path("error");
            if (error.isMissingNode() || error.isNull()) {
                continue;
            }
            String docId = action.path("_id").asText("");
            int status = action.path("status").asInt(0);
            String reason = error.path("reason").asText(error.toString());
            failures.add("id=" + docId + ",status=" + status + ",reason=" + reason);
            if (failures.size() >= 3) {
                break;
            }
        }
        if (failures.isEmpty()) {
            return "存在失败项，但未返回可识别错误详情";
        }
        return String.join(" | ", failures);
    }

    private record BulkOperationPayload(String docId, Map<String, Object> source) {
    }
}
