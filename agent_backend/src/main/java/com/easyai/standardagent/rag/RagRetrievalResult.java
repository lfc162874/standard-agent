package com.easyai.standardagent.rag;

import com.easyai.standardagent.vector.VectorSearchHit;

import java.util.List;

/**
 * RAG 检索结果。
 *
 * @param context 拼接后的上下文文本
 * @param references 引用信息列表
 * @param hits 命中分片列表
 */
public record RagRetrievalResult(
    String context,
    List<RagReference> references,
    List<VectorSearchHit> hits
) {
}
