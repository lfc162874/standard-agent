package com.easyai.standardagent.vector;

/**
 * 向量生成服务。
 */
public interface VectorEmbeddingService {

    /**
     * 为文本生成向量。
     */
    float[] embed(String text);
}
