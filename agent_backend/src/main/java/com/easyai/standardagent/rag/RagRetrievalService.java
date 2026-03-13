package com.easyai.standardagent.rag;

/**
 * RAG 检索服务。
 */
public interface RagRetrievalService {

    /**
     * 按用户问题执行向量检索并返回上下文与引用。
     */
    RagRetrievalResult retrieve(String question, Integer topK);
}
