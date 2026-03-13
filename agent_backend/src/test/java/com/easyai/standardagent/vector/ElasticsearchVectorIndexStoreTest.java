package com.easyai.standardagent.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.elasticsearch.client.RestHighLevelClient;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

/**
 * Elasticsearch 向量检索 DSL 构建测试。
 */
class ElasticsearchVectorIndexStoreTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ElasticsearchVectorIndexStore createStore(String mode) {
        RestHighLevelClient client = Mockito.mock(RestHighLevelClient.class);
        VectorProperties properties = new VectorProperties();
        properties.getSearch().setMode(mode);
        properties.getSearch().setNumCandidates(120);
        return new ElasticsearchVectorIndexStore(client, properties);
    }

    @Test
    void shouldBuildScriptScoreBodyWithFileFilter() throws Exception {
        ElasticsearchVectorIndexStore store = createStore("script_score");

        String json = store.buildVectorSearchBody(new float[]{0.1F, 0.2F}, 5, "FILE", List.of("101", "102"));
        JsonNode root = OBJECT_MAPPER.readTree(json);

        JsonNode filter = root.path("query").path("script_score").path("query").path("bool").path("filter");
        Assertions.assertTrue(filter.isArray());
        Assertions.assertEquals(2, filter.size());
        Assertions.assertEquals("FILE", filter.get(0).path("term").path("source_type").asText());
        Assertions.assertTrue(filter.get(1).path("terms").path("source_id").isArray());
    }

    @Test
    void shouldBuildKnnBodyWithFileFilter() throws Exception {
        ElasticsearchVectorIndexStore store = createStore("knn_hnsw");

        String json = store.buildKnnSearchBody(new float[]{0.1F, 0.2F}, 8, "FILE", List.of("2001"));
        JsonNode root = OBJECT_MAPPER.readTree(json);

        JsonNode knn = root.path("knn");
        Assertions.assertTrue(knn.isObject());
        Assertions.assertEquals(8, knn.path("k").asInt());
        Assertions.assertTrue(knn.path("filter").isObject());
        Assertions.assertTrue(knn.path("filter").path("bool").path("filter").isArray());
    }
}
