package com.easyai.standardagent.vector;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 向量维护模块配置。
 */
@Data
@ConfigurationProperties(prefix = "agent.vector")
public class VectorProperties {

    /**
     * 是否启用向量维护模块。
     */
    private boolean enabled = true;

    /**
     * 向量存储实现：elasticsearch 或 memory。
     */
    private String store = "memory";

    /**
     * 构建分页大小。
     */
    private int pageSize = 100;

    /**
     * 批量写入大小。
     */
    private int batchSize = 50;

    /**
     * 切分 chunk 最大字符数。
     */
    private int chunkMaxChars = 1600;

    /**
     * Embedding 维度。
     */
    private int embeddingDims = 1024;

    /**
     * Embedding 失败重试次数。
     */
    private int embeddingRetryTimes = 3;

    /**
     * 重试基础间隔（毫秒）。
     */
    private long embeddingRetryBaseDelayMs = 300;

    /**
     * 索引配置。
     */
    private Index index = new Index();

    /**
     * 异步队列配置。
     */
    private Queue queue = new Queue();

    /**
     * 检索配置。
     */
    private Search search = new Search();

    @Data
    public static class Index {

        /**
         * 元数据索引名前缀。
         */
        private String metaPrefix = "standard_meta_index_v1";

        /**
         * 条款索引名前缀。
         */
        private String clausePrefix = "standard_meta_index_v1";

        /**
         * 元数据索引别名。
         */
        private String metaAlias = "standard_meta_index_v1";

        /**
         * 条款索引别名。
         */
        private String clauseAlias = "standard_meta_index_v1";
    }

    @Data
    public static class Queue {

        /**
         * Kafka topic 名称。
         */
        private String topic = "agent-vector-build-task";

        /**
         * Kafka 消费组。
         */
        private String groupId = "standard-agent-vector-builders-v2";
    }

    @Data
    public static class Search {

        /**
         * 向量检索模式：
         * 1. knn_hnsw：使用 Elasticsearch KNN（HNSW ANN）检索。
         * 2. script_score：使用脚本余弦相似度检索（全量扫描，准确但慢）。
         */
        private String mode = "knn_hnsw";

        /**
         * KNN 候选集大小（num_candidates）。
         * 数值越大召回通常越稳，但延迟和资源开销更高。
         */
        private int numCandidates = 120;

        /**
         * KNN 查询失败时是否自动回退到 script_score。
         * 建议开启，兼容不同 ES/OpenSearch 版本差异。
         */
        private boolean fallbackToScriptScore = true;
    }
}
