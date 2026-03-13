package com.easyai.standardagent.vector;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版向量索引存储，主要用于本地联调与测试环境。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agent.vector", name = "store", havingValue = "memory", matchIfMissing = true)
public class InMemoryVectorIndexStore implements VectorIndexStore {

    private final Map<String, Map<String, VectorChunkDocument>> indexStore = new ConcurrentHashMap<>();
    private final Map<String, String> aliasStore = new ConcurrentHashMap<>();

    @Override
    public String storeType() {
        return "memory";
    }

    @Override
    public void ensureIndex(String indexName, int dims) {
        indexStore.computeIfAbsent(indexName, key -> new ConcurrentHashMap<>());
    }

    @Override
    public void upsert(String indexName, java.util.List<VectorChunkDocument> documents) {
        if (CollectionUtils.isEmpty(documents)) {
            return;
        }
        Map<String, VectorChunkDocument> docs = indexStore.computeIfAbsent(indexName, key -> new ConcurrentHashMap<>());
        for (VectorChunkDocument document : documents) {
            if (document == null || !StringUtils.hasText(document.getDocId())) {
                continue;
            }
            docs.put(document.getDocId(), document);
        }
    }

    @Override
    public void deleteBySourceId(String indexName, String sourceId) {
        if (!StringUtils.hasText(sourceId)) {
            return;
        }
        Map<String, VectorChunkDocument> docs = indexStore.get(resolveIndexName(indexName));
        if (docs == null || docs.isEmpty()) {
            return;
        }
        docs.entrySet().removeIf(entry -> sourceId.equals(entry.getValue().getSourceId()));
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
        Map<String, VectorChunkDocument> docs = indexStore.get(resolveIndexName(indexName));
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        Set<String> sourceIdFilterSet = normalizeSourceIds(sourceIds);
        String normalizedSourceType = StringUtils.hasText(sourceType) ? sourceType.trim() : null;

        List<VectorSearchHit> hits = new ArrayList<>();
        for (VectorChunkDocument doc : docs.values()) {
            if (doc == null || doc.getVector() == null || doc.getVector().length == 0) {
                continue;
            }
            if (StringUtils.hasText(normalizedSourceType)
                && !normalizedSourceType.equalsIgnoreCase(doc.getSourceType())) {
                continue;
            }
            if (!sourceIdFilterSet.isEmpty()
                && (!StringUtils.hasText(doc.getSourceId()) || !sourceIdFilterSet.contains(doc.getSourceId().trim()))) {
                continue;
            }
            double score = cosineSimilarity(queryVector, doc.getVector());
            hits.add(new VectorSearchHit(
                doc.getDocId(),
                doc.getSourceType(),
                doc.getSourceId(),
                doc.getChunkIndex(),
                doc.getTitle(),
                doc.getContent(),
                score
            ));
        }

        return hits.stream()
            .sorted(Comparator.comparing(VectorSearchHit::score, Comparator.nullsLast(Double::compareTo)).reversed())
            .limit(topK)
            .toList();
    }

    @Override
    public long count(String indexName) {
        Map<String, VectorChunkDocument> docs = indexStore.get(resolveIndexName(indexName));
        return docs == null ? 0L : docs.size();
    }

    @Override
    public void switchAlias(String aliasName, String indexName) {
        aliasStore.put(aliasName, indexName);
        log.info("内存向量索引别名切换成功。alias={}, index={}", aliasName, indexName);
    }

    private String resolveIndexName(String indexName) {
        String resolved = aliasStore.get(indexName);
        return StringUtils.hasText(resolved) ? resolved : indexName;
    }

    private Set<String> normalizeSourceIds(List<String> sourceIds) {
        if (CollectionUtils.isEmpty(sourceIds)) {
            return Set.of();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String sourceId : sourceIds) {
            if (!StringUtils.hasText(sourceId)) {
                continue;
            }
            set.add(sourceId.trim());
        }
        return set;
    }

    private double cosineSimilarity(float[] a, float[] b) {
        int length = Math.min(a.length, b.length);
        if (length <= 0) {
            return 0D;
        }
        double dot = 0D;
        double normA = 0D;
        double normB = 0D;
        for (int i = 0; i < length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA <= 0D || normB <= 0D) {
            return 0D;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
