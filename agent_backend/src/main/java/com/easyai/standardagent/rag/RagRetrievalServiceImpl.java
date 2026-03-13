package com.easyai.standardagent.rag;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.domain.Clause;
import com.easyai.standardagent.domain.StandardMetaSync;
import com.easyai.standardagent.repository.ClauseRepository;
import com.easyai.standardagent.repository.StandardMetaSyncRepository;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import com.easyai.standardagent.vector.VectorProperties;
import com.easyai.standardagent.vector.VectorSearchHit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RAG 两步检索实现。
 * 流程：问题向量化 -> 向量召回 -> 上下文拼接 -> 引用构建。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagRetrievalServiceImpl implements RagRetrievalService {

    private final RagProperties ragProperties;
    private final VectorProperties vectorProperties;
    private final VectorEmbeddingService embeddingService;
    private final VectorIndexStore vectorIndexStore;
    private final StandardMetaSyncRepository standardMetaSyncRepository;
    private final ClauseRepository clauseRepository;

    @Override
    public RagRetrievalResult retrieve(String question, Integer topK) {
        if (!StringUtils.hasText(question)) {
            return new RagRetrievalResult("", List.of(), List.of());
        }

        int safeTopK = normalizeTopK(topK);
        float[] queryVector = embeddingService.embed(question.trim());

        List<VectorSearchHit> hits = new ArrayList<>();
        // 允许通过配置关闭某一类检索源；同时避免同一别名重复检索。
        Set<String> searchedAliases = new HashSet<>();
        addHitsByAlias(hits, searchedAliases, vectorProperties.getIndex().getMetaAlias(), queryVector, safeTopK, "META");
        addHitsByAlias(hits, searchedAliases, vectorProperties.getIndex().getClauseAlias(), queryVector, safeTopK, "CLAUSE");

        List<VectorSearchHit> mergedHits = mergeAndFilterHits(hits, safeTopK);
        String context = buildContext(mergedHits);
        List<RagReference> references = buildReferences(mergedHits);

        if (log.isDebugEnabled()) {
            log.debug(
                "【RAG检索】questionLength={}, topK={}, hitCount={}, referenceCount={}, contextChars={}",
                question.length(),
                safeTopK,
                mergedHits.size(),
                references.size(),
                context.length()
            );
        }

        return new RagRetrievalResult(context, references, mergedHits);
    }

    /**
     * 按别名执行检索并追加命中结果。
     * 1. 别名为空时直接跳过（用于“仅启用元数据检索”等场景）。
     * 2. 同一别名只检索一次，避免重复召回。
     */
    private void addHitsByAlias(List<VectorSearchHit> targetHits,
                                Set<String> searchedAliases,
                                String aliasName,
                                float[] queryVector,
                                int topK,
                                String sourceLabel) {
        if (!StringUtils.hasText(aliasName)) {
            if (log.isDebugEnabled()) {
                log.debug("【RAG检索】已跳过{}检索，原因=alias为空。", sourceLabel);
            }
            return;
        }
        String normalizedAlias = aliasName.trim();
        if (!searchedAliases.add(normalizedAlias)) {
            if (log.isDebugEnabled()) {
                log.debug("【RAG检索】已跳过{}检索，原因=alias重复。alias={}", sourceLabel, normalizedAlias);
            }
            return;
        }
        targetHits.addAll(vectorIndexStore.search(normalizedAlias, queryVector, topK));
    }

    private int normalizeTopK(Integer topK) {
        int configured = Math.max(1, ragProperties.getTopK());
        if (topK == null || topK <= 0) {
            return configured;
        }
        // 保护系统稳定性，接口层若不限制，这里也兜底最大 20。
        return Math.min(topK, 20);
    }

    private List<VectorSearchHit> mergeAndFilterHits(List<VectorSearchHit> hits, int topK) {
        if (hits == null || hits.isEmpty()) {
            return List.of();
        }
        Double minScore = ragProperties.getMinScore();
        List<VectorSearchHit> sorted = hits.stream()
            .filter(hit -> hit != null && StringUtils.hasText(hit.docId()) && StringUtils.hasText(hit.content()))
            .filter(hit -> minScore == null || hit.score() == null || hit.score() >= minScore)
            .sorted(Comparator.comparing(VectorSearchHit::score, Comparator.nullsLast(Double::compareTo)).reversed())
            .toList();

        LinkedHashMap<String, VectorSearchHit> dedup = new LinkedHashMap<>();
        for (VectorSearchHit hit : sorted) {
            dedup.putIfAbsent(hit.docId(), hit);
            if (dedup.size() >= topK) {
                break;
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private String buildContext(List<VectorSearchHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return "";
        }
        int maxContextChars = Math.max(500, ragProperties.getMaxContextChars());
        StringBuilder builder = new StringBuilder();
        int seq = 0;
        for (VectorSearchHit hit : hits) {
            seq++;
            String block = buildContextBlock(seq, hit);
            if (builder.length() + block.length() > maxContextChars) {
                break;
            }
            builder.append(block);
        }
        return builder.toString().trim();
    }

    private String buildContextBlock(int seq, VectorSearchHit hit) {
        String sourceType = StringUtils.hasText(hit.sourceType()) ? hit.sourceType().trim().toUpperCase(Locale.ROOT) : "UNKNOWN";
        String title = safeText(hit.title(), "未命名文档");
        String content = safeText(hit.content(), "");
        return """
            【检索片段%s】
            来源类型：%s
            标题：%s
            内容：%s

            """.formatted(seq, sourceType, title, content);
    }

    private List<RagReference> buildReferences(List<VectorSearchHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return List.of();
        }
        Set<String> metaSourceIds = hits.stream()
            .filter(hit -> "META".equalsIgnoreCase(hit.sourceType()))
            .map(VectorSearchHit::sourceId)
            .filter(StringUtils::hasText)
            .collect(Collectors.toCollection(LinkedHashSet::new));

        Set<Long> clauseIds = hits.stream()
            .filter(hit -> "CLAUSE".equalsIgnoreCase(hit.sourceType()))
            .map(VectorSearchHit::sourceId)
            .filter(StringUtils::hasText)
            .filter(value -> value.chars().allMatch(Character::isDigit))
            .map(Long::parseLong)
            .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<String, StandardMetaSync> metaMap = queryMetaMap(metaSourceIds);
        Map<Long, Clause> clauseMap = queryClauseMap(clauseIds);

        int maxTextChars = Math.max(80, ragProperties.getReferenceTextMaxChars());
        List<RagReference> references = new ArrayList<>();
        for (VectorSearchHit hit : hits) {
            String sourceType = hit.sourceType() == null ? "" : hit.sourceType().trim().toUpperCase(Locale.ROOT);
            String standard = null;
            String clause = null;

            if ("META".equals(sourceType)) {
                StandardMetaSync meta = metaMap.get(hit.sourceId());
                if (meta != null) {
                    standard = firstNonBlank(meta.getA100(), meta.getA298(), hit.title(), hit.sourceId());
                } else {
                    standard = firstNonBlank(hit.title(), hit.sourceId());
                }
            } else if ("CLAUSE".equals(sourceType)) {
                Clause clauseRow = parseClause(clauseMap, hit.sourceId());
                if (clauseRow != null) {
                    standard = firstNonBlank(clauseRow.getStandardId(), hit.title(), hit.sourceId());
                    clause = firstNonBlank(clauseRow.getClauseNo(), String.valueOf(clauseRow.getId()));
                } else {
                    standard = firstNonBlank(hit.title(), hit.sourceId());
                }
            } else {
                standard = firstNonBlank(hit.title(), hit.sourceId());
            }

            references.add(new RagReference(
                standard,
                clause,
                clipText(hit.content(), maxTextChars),
                sourceType,
                hit.sourceId(),
                hit.score()
            ));
        }
        return references;
    }

    private Map<String, StandardMetaSync> queryMetaMap(Set<String> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return Map.of();
        }
        List<StandardMetaSync> rows = standardMetaSyncRepository.selectList(
            new LambdaQueryWrapper<StandardMetaSync>()
                .in(StandardMetaSync::getA001, sourceIds)
                .eq(StandardMetaSync::getIsDeleted, 0)
        );
        return rows.stream()
            .filter(row -> StringUtils.hasText(row.getA001()))
            .collect(Collectors.toMap(StandardMetaSync::getA001, row -> row, (a, b) -> a));
    }

    private Map<Long, Clause> queryClauseMap(Set<Long> clauseIds) {
        if (clauseIds == null || clauseIds.isEmpty()) {
            return Map.of();
        }
        List<Clause> rows = clauseRepository.selectList(
            new LambdaQueryWrapper<Clause>()
                .in(Clause::getId, clauseIds)
                .eq(Clause::getIsDeleted, 0)
        );
        return rows.stream().collect(Collectors.toMap(Clause::getId, row -> row, (a, b) -> a));
    }

    private Clause parseClause(Map<Long, Clause> clauseMap, String sourceId) {
        if (clauseMap == null || clauseMap.isEmpty() || !StringUtils.hasText(sourceId)) {
            return null;
        }
        if (!sourceId.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return clauseMap.get(Long.parseLong(sourceId));
    }

    private String clipText(String text, int maxChars) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxChars) {
            return trimmed;
        }
        return trimmed.substring(0, maxChars) + "...";
    }

    private String safeText(String text, String defaultText) {
        return StringUtils.hasText(text) ? text.trim() : defaultText;
    }

    private String firstNonBlank(String... candidates) {
        if (candidates == null) {
            return null;
        }
        for (String candidate : candidates) {
            if (StringUtils.hasText(candidate)) {
                return candidate.trim();
            }
        }
        return null;
    }
}
