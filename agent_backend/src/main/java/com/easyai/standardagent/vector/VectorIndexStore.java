package com.easyai.standardagent.vector;

import java.util.List;

/**
 * 向量索引存储接口。
 */
public interface VectorIndexStore {

    /**
     * 当前存储实现类型。
     */
    String storeType();

    /**
     * 确保索引存在，不存在则创建。
     */
    void ensureIndex(String indexName, int dims);

    /**
     * 批量写入向量文档。
     */
    void upsert(String indexName, List<VectorChunkDocument> documents);

    /**
     * 删除同一来源ID的旧向量文档。
     */
    void deleteBySourceId(String indexName, String sourceId);

    /**
     * 按查询向量执行相似度检索。
     */
    List<VectorSearchHit> search(String indexName, float[] queryVector, int topK);

    /**
     * 按查询向量执行相似度检索，并附带来源过滤条件。
     *
     * @param sourceType 来源类型（例如 FILE/META/CLAUSE），可为空
     * @param sourceIds 来源业务ID列表，可为空
     */
    default List<VectorSearchHit> search(String indexName,
                                         float[] queryVector,
                                         int topK,
                                         String sourceType,
                                         List<String> sourceIds) {
        return search(indexName, queryVector, topK);
    }

    /**
     * 获取索引文档总数。
     */
    long count(String indexName);

    /**
     * 切换别名到指定索引。
     */
    void switchAlias(String aliasName, String indexName);
}
