package com.easyai.standardagent.agent.query;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.easyai.standardagent.domain.AgentFile;
import com.easyai.standardagent.domain.AgentFileContent;
import com.easyai.standardagent.domain.AgentFileParseResult;
import com.easyai.standardagent.domain.AgentVectorChunk;
import com.easyai.standardagent.fileparse.FileParseProperties;
import com.easyai.standardagent.fileparse.FileParseStatus;
import com.easyai.standardagent.repository.AgentFileContentRepository;
import com.easyai.standardagent.repository.AgentFileParseResultRepository;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.AgentVectorChunkRepository;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import com.easyai.standardagent.vector.VectorSearchHit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Agent Tool 执行器。
 * 负责文件筛选、内容定位、向量检索与元数据读取。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentToolExecutor {

    private static final Pattern PAGE_NO_PATTERN = Pattern.compile("第\\s*(\\d+)\\s*页");

    private final AgentFileRepository agentFileRepository;
    private final AgentFileContentRepository agentFileContentRepository;
    private final AgentFileParseResultRepository agentFileParseResultRepository;
    private final AgentVectorChunkRepository agentVectorChunkRepository;
    private final VectorEmbeddingService vectorEmbeddingService;
    private final VectorIndexStore vectorIndexStore;
    private final FileParseProperties fileParseProperties;
    private final AgentQueryProperties agentQueryProperties;

    /**
     * file_search：解析可用文件范围。
     * 1. 传 fileIds：按权限与可用性过滤。
     * 2. 不传 fileIds：自动筛选当前用户可用文件。
     */
    public AgentToolResult<List<Long>> fileSearch(Long userId, List<Long> requestedFileIds) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("userId", userId);
        request.put("requestedFileIds", safeIdList(requestedFileIds));

        return runTool("file_search", request, List.of(), () -> {
            if (userId == null) {
                return ToolPayload.success(List.of(), Map.of("message", "缺少用户上下文"));
            }
            if (!CollectionUtils.isEmpty(requestedFileIds)) {
                return doManualFileFilter(userId, requestedFileIds);
            }
            return doAutoFileSearch(userId);
        });
    }

    /**
     * file_content_lookup：按页码/关键词定位结构化内容。
     */
    public AgentToolResult<List<AgentEvidence>> fileContentLookup(String question, List<Long> fileIds, int topK) {
        int safeTopK = Math.max(1, topK);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("question", clipText(question, 120));
        request.put("fileIds", safeIdList(fileIds));
        request.put("topK", safeTopK);

        return runTool("file_content_lookup", request, List.of(), () -> {
            if (CollectionUtils.isEmpty(fileIds)) {
                return ToolPayload.success(List.of(), Map.of("hitCount", 0, "reason", "fileIds 为空"));
            }
            Integer pageNo = extractPageNo(question);
            List<AgentFileContent> rows = queryContentRows(fileIds, question, pageNo, safeTopK);
            Map<Long, String> fileNameMap = queryFileNameMap(fileIds);
            List<AgentEvidence> evidences = toContentEvidences(rows, fileNameMap, pageNo != null);
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("pageNo", pageNo);
            summary.put("hitCount", evidences.size());
            summary.put("fallbackByKeyword", pageNo == null || evidences.isEmpty());
            return ToolPayload.success(evidences, summary);
        });
    }

    /**
     * file_vector_retrieve：按文件范围执行向量检索。
     * 若向量检索无命中，自动回退关键词检索。
     */
    public AgentToolResult<List<AgentEvidence>> fileVectorRetrieve(String question, List<Long> fileIds, int topK) {
        int safeTopK = Math.max(1, topK);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("question", clipText(question, 120));
        request.put("fileIds", safeIdList(fileIds));
        request.put("topK", safeTopK);
        request.put("indexName", fileParseProperties.getVector().getIndexName());

        return runTool("file_vector_retrieve", request, List.of(), () -> {
            if (CollectionUtils.isEmpty(fileIds) || !StringUtils.hasText(question)) {
                return ToolPayload.success(List.of(), Map.of("hitCount", 0, "reason", "参数不足"));
            }

            float[] queryVector = vectorEmbeddingService.embed(question.trim());
            List<String> sourceIds = fileIds.stream().map(String::valueOf).toList();
            List<VectorSearchHit> hits = vectorIndexStore.search(
                fileParseProperties.getVector().getIndexName(),
                queryVector,
                safeTopK,
                "FILE",
                sourceIds
            );

            if (CollectionUtils.isEmpty(hits)) {
                List<AgentFileContent> fallbackRows = queryContentRows(fileIds, question, null,
                    Math.min(safeTopK, Math.max(1, agentQueryProperties.getMaxKeywordFallbackHits())));
                Map<Long, String> fileNameMap = queryFileNameMap(fileIds);
                List<AgentEvidence> fallbackEvidences = toContentEvidences(fallbackRows, fileNameMap, false);
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("vectorHitCount", 0);
                summary.put("fallbackKeywordHitCount", fallbackEvidences.size());
                return ToolPayload.degraded(fallbackEvidences, summary, "向量召回为空，已回退关键词检索");
            }

            List<String> vectorIds = hits.stream()
                .map(VectorSearchHit::docId)
                .filter(StringUtils::hasText)
                .toList();
            Map<String, AgentVectorChunk> chunkMap = queryChunkMap(vectorIds);

            Set<Long> evidenceFileIds = new LinkedHashSet<>(fileIds);
            for (VectorSearchHit hit : hits) {
                Long fileId = parseLong(hit.sourceId());
                AgentVectorChunk chunk = chunkMap.get(hit.docId());
                if (chunk != null && chunk.getFileId() != null) {
                    fileId = chunk.getFileId();
                }
                if (fileId != null) {
                    evidenceFileIds.add(fileId);
                }
            }

            Map<Long, String> fileNameMap = queryFileNameMap(evidenceFileIds);
            List<AgentEvidence> evidences = new ArrayList<>();
            for (VectorSearchHit hit : hits) {
                AgentVectorChunk chunk = chunkMap.get(hit.docId());
                Long fileId = chunk != null && chunk.getFileId() != null ? chunk.getFileId() : parseLong(hit.sourceId());
                if (fileId == null) {
                    continue;
                }
                Integer pageNo = chunk != null && chunk.getPageNo() != null ? chunk.getPageNo() : 1;
                evidences.add(new AgentEvidence(
                    fileId,
                    fileNameMap.getOrDefault(fileId, "file-" + fileId),
                    pageNo,
                    hit.docId(),
                    hit.score(),
                    clipText(hit.content(), agentQueryProperties.getMaxEvidenceContentChars())
                ));
            }

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("vectorHitCount", hits.size());
            summary.put("evidenceCount", evidences.size());
            return ToolPayload.success(evidences, summary);
        });
    }

    /**
     * file_metadata_get：读取文件解析元数据。
     */
    public AgentToolResult<Map<Long, AgentFileMetadata>> fileMetadataGet(List<Long> fileIds) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("fileIds", safeIdList(fileIds));

        return runTool("file_metadata_get", request, Map.of(), () -> {
            if (CollectionUtils.isEmpty(fileIds)) {
                return ToolPayload.success(Map.of(), Map.of("metadataCount", 0));
            }
            List<Long> normalized = safeIdList(fileIds);
            Map<Long, String> fileNameMap = queryFileNameMap(normalized);
            List<AgentFileParseResult> rows = agentFileParseResultRepository.selectList(
                new LambdaQueryWrapper<AgentFileParseResult>()
                    .in(AgentFileParseResult::getFileId, normalized)
                    .eq(AgentFileParseResult::getIsDeleted, 0)
                    .orderByDesc(AgentFileParseResult::getParseTime)
                    .orderByDesc(AgentFileParseResult::getId)
            );

            Map<Long, AgentFileMetadata> metadataMap = new LinkedHashMap<>();
            for (Long fileId : normalized) {
                if (!fileNameMap.containsKey(fileId)) {
                    continue;
                }
                metadataMap.put(fileId, new AgentFileMetadata(fileId, fileNameMap.get(fileId), null, null, null));
            }
            for (AgentFileParseResult row : rows) {
                if (row == null || row.getFileId() == null || metadataMap.containsKey(row.getFileId())
                    && metadataMap.get(row.getFileId()).parseEngine() != null) {
                    continue;
                }
                metadataMap.put(row.getFileId(), new AgentFileMetadata(
                    row.getFileId(),
                    fileNameMap.getOrDefault(row.getFileId(), "file-" + row.getFileId()),
                    row.getParseEngine(),
                    row.getPageCount(),
                    row.getParseTime()
                ));
            }

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("metadataCount", metadataMap.size());
            return ToolPayload.success(metadataMap, summary);
        });
    }

    private ToolPayload<List<Long>> doManualFileFilter(Long userId, List<Long> requestedFileIds) {
        List<Long> normalized = safeIdList(requestedFileIds);
        if (normalized.isEmpty()) {
            return ToolPayload.success(List.of(), Map.of("usableCount", 0, "reason", "入参为空"));
        }

        List<AgentFile> files = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .in(AgentFile::getId, normalized)
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getParseStatus, FileParseStatus.SUCCESS.code())
                .eq(AgentFile::getIsDeleted, 0)
        );

        Set<Long> available = files.stream().map(AgentFile::getId).collect(Collectors.toSet());
        List<Long> usable = normalized.stream().filter(available::contains).toList();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("autoSelected", false);
        summary.put("requestedCount", normalized.size());
        summary.put("usableCount", usable.size());
        summary.put("skippedCount", normalized.size() - usable.size());
        return ToolPayload.success(usable, summary);
    }

    private ToolPayload<List<Long>> doAutoFileSearch(Long userId) {
        int maxAutoFiles = Math.max(1, agentQueryProperties.getMaxAutoFiles());
        int queryLimit = Math.max(maxAutoFiles, maxAutoFiles * 3);

        List<AgentFile> candidates = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getParseStatus, FileParseStatus.SUCCESS.code())
                .eq(AgentFile::getIsDeleted, 0)
                .orderByDesc(AgentFile::getUpdatedAt)
                .orderByDesc(AgentFile::getId)
                .last("limit " + queryLimit)
        );

        if (CollectionUtils.isEmpty(candidates)) {
            return ToolPayload.success(List.of(), Map.of("autoSelected", true, "usableCount", 0));
        }

        List<Long> candidateIds = candidates.stream().map(AgentFile::getId).toList();
        Map<Long, Long> vectorCountMap = queryVectorChunkCountMap(candidateIds);

        List<Long> selected = new ArrayList<>();
        for (AgentFile candidate : candidates) {
            Long vectorCount = vectorCountMap.get(candidate.getId());
            if (vectorCount == null || vectorCount <= 0) {
                continue;
            }
            selected.add(candidate.getId());
            if (selected.size() >= maxAutoFiles) {
                break;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("autoSelected", true);
        summary.put("candidateCount", candidateIds.size());
        summary.put("usableCount", selected.size());
        summary.put("maxAutoFiles", maxAutoFiles);
        return ToolPayload.success(selected, summary);
    }

    private List<AgentFileContent> queryContentRows(List<Long> fileIds, String question, Integer pageNo, int topK) {
        int safeLimit = Math.max(1, topK);
        LambdaQueryWrapper<AgentFileContent> pageWrapper = new LambdaQueryWrapper<AgentFileContent>()
            .in(AgentFileContent::getFileId, fileIds)
            .eq(AgentFileContent::getIsDeleted, 0)
            .orderByAsc(AgentFileContent::getPageNo)
            .orderByAsc(AgentFileContent::getSortNo)
            .orderByAsc(AgentFileContent::getId)
            .last("limit " + safeLimit);

        if (pageNo != null) {
            pageWrapper.eq(AgentFileContent::getPageNo, pageNo);
            List<AgentFileContent> pageRows = agentFileContentRepository.selectList(pageWrapper);
            if (!CollectionUtils.isEmpty(pageRows)) {
                return pageRows;
            }
        }

        List<String> keywords = extractKeywordCandidates(question);
        if (keywords.isEmpty()) {
            return agentFileContentRepository.selectList(pageWrapper);
        }

        LambdaQueryWrapper<AgentFileContent> keywordWrapper = new LambdaQueryWrapper<AgentFileContent>()
            .in(AgentFileContent::getFileId, fileIds)
            .eq(AgentFileContent::getIsDeleted, 0)
            .and(wrapper -> {
                boolean first = true;
                for (String keyword : keywords) {
                    if (first) {
                        wrapper.like(AgentFileContent::getContentText, keyword);
                        first = false;
                    } else {
                        wrapper.or().like(AgentFileContent::getContentText, keyword);
                    }
                }
            })
            .orderByAsc(AgentFileContent::getPageNo)
            .orderByAsc(AgentFileContent::getSortNo)
            .orderByAsc(AgentFileContent::getId)
            .last("limit " + safeLimit);
        return agentFileContentRepository.selectList(keywordWrapper);
    }

    private List<AgentEvidence> toContentEvidences(List<AgentFileContent> rows, Map<Long, String> fileNameMap, boolean strictPageMatch) {
        if (CollectionUtils.isEmpty(rows)) {
            return List.of();
        }
        List<AgentEvidence> evidences = new ArrayList<>(rows.size());
        int index = 0;
        for (AgentFileContent row : rows) {
            if (row == null || row.getFileId() == null || !StringUtils.hasText(row.getContentText())) {
                continue;
            }
            double score = strictPageMatch ? 1.0D : Math.max(0.2D, 0.8D - index * 0.05D);
            index++;
            evidences.add(new AgentEvidence(
                row.getFileId(),
                fileNameMap.getOrDefault(row.getFileId(), "file-" + row.getFileId()),
                row.getPageNo() == null ? 1 : row.getPageNo(),
                "CONTENT_" + row.getId(),
                score,
                clipText(row.getContentText(), agentQueryProperties.getMaxEvidenceContentChars())
            ));
        }
        return evidences;
    }

    private Map<String, AgentVectorChunk> queryChunkMap(List<String> vectorIds) {
        if (CollectionUtils.isEmpty(vectorIds)) {
            return Map.of();
        }
        List<AgentVectorChunk> chunks = agentVectorChunkRepository.selectList(
            new LambdaQueryWrapper<AgentVectorChunk>()
                .in(AgentVectorChunk::getVectorId, vectorIds)
                .eq(AgentVectorChunk::getIsDeleted, 0)
        );
        Map<String, AgentVectorChunk> result = new LinkedHashMap<>();
        for (AgentVectorChunk chunk : chunks) {
            if (chunk == null || !StringUtils.hasText(chunk.getVectorId())) {
                continue;
            }
            result.putIfAbsent(chunk.getVectorId(), chunk);
        }
        return result;
    }

    private Map<Long, Long> queryVectorChunkCountMap(List<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return Map.of();
        }
        QueryWrapper<AgentVectorChunk> wrapper = new QueryWrapper<>();
        wrapper.select("file_id", "count(1) as cnt")
            .in("file_id", fileIds)
            .eq("is_deleted", 0)
            .groupBy("file_id");

        List<Map<String, Object>> rows = agentVectorChunkRepository.selectMaps(wrapper);
        if (CollectionUtils.isEmpty(rows)) {
            return Map.of();
        }
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Long fileId = parseLong(firstValueIgnoreCase(row, "file_id"));
            Long cnt = parseLong(firstValueIgnoreCase(row, "cnt"));
            if (fileId != null) {
                result.put(fileId, cnt == null ? 0L : cnt);
            }
        }
        return result;
    }

    private Map<Long, String> queryFileNameMap(Collection<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return Map.of();
        }
        List<Long> normalized = safeIdList(fileIds);
        if (normalized.isEmpty()) {
            return Map.of();
        }
        List<AgentFile> files = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .in(AgentFile::getId, normalized)
                .eq(AgentFile::getIsDeleted, 0)
        );
        if (CollectionUtils.isEmpty(files)) {
            return Map.of();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (AgentFile file : files) {
            if (file == null || file.getId() == null) {
                continue;
            }
            result.put(file.getId(), StringUtils.hasText(file.getFileName()) ? file.getFileName() : "file-" + file.getId());
        }
        return result;
    }

    private Integer extractPageNo(String question) {
        if (!StringUtils.hasText(question)) {
            return null;
        }
        Matcher matcher = PAGE_NO_PATTERN.matcher(question);
        if (!matcher.find()) {
            return null;
        }
        return parseInt(matcher.group(1));
    }

    private List<String> extractKeywordCandidates(String question) {
        if (!StringUtils.hasText(question)) {
            return List.of();
        }
        String normalized = question.trim()
            .replaceAll("[，。！？；：、“”‘’（）()【】\\[\\]{}<>《》,.!?;:\"'\\r\\n\\t]", " ")
            .replaceAll("\\s+", " ");

        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String token : normalized.split(" ")) {
            if (!StringUtils.hasText(token)) {
                continue;
            }
            String keyword = token.trim();
            if (keyword.length() < 2) {
                continue;
            }
            if (keyword.length() > 20) {
                keyword = keyword.substring(0, 20);
            }
            result.add(keyword);
            if (result.size() >= 5) {
                break;
            }
        }
        if (result.isEmpty()) {
            result.add(clipText(normalized, 20));
        }
        return result.stream().filter(StringUtils::hasText).toList();
    }

    private <T> AgentToolResult<T> runTool(String toolName,
                                           Map<String, Object> request,
                                           T fallbackData,
                                           Supplier<ToolPayload<T>> supplier) {
        long start = System.currentTimeMillis();
        int timeoutMs = Math.max(500, agentQueryProperties.getToolTimeoutMs());

        try {
            ToolPayload<T> payload = CompletableFuture.supplyAsync(supplier)
                .get(timeoutMs, TimeUnit.MILLISECONDS);
            AgentToolStatus status = StringUtils.hasText(payload.degradeReason())
                ? AgentToolStatus.DEGRADED
                : AgentToolStatus.SUCCESS;
            AgentToolTrace trace = new AgentToolTrace(
                toolName,
                status,
                System.currentTimeMillis() - start,
                request,
                payload.resultSummary(),
                payload.degradeReason(),
                null,
                LocalDateTime.now()
            );
            return new AgentToolResult<>(payload.data(), trace);
        } catch (TimeoutException ex) {
            log.warn("Tool 执行超时。tool={}, timeoutMs={}", toolName, timeoutMs);
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("timeoutMs", timeoutMs);
            summary.put("fallbackApplied", true);
            AgentToolTrace trace = new AgentToolTrace(
                toolName,
                AgentToolStatus.TIMEOUT,
                System.currentTimeMillis() - start,
                request,
                summary,
                "Tool 执行超时，已返回部分结果",
                null,
                LocalDateTime.now()
            );
            return new AgentToolResult<>(fallbackData, trace);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            AgentToolTrace trace = new AgentToolTrace(
                toolName,
                AgentToolStatus.FAILED,
                System.currentTimeMillis() - start,
                request,
                Map.of("fallbackApplied", true),
                null,
                "执行被中断",
                LocalDateTime.now()
            );
            return new AgentToolResult<>(fallbackData, trace);
        } catch (Exception ex) {
            String error = sanitizeError(ex.getMessage());
            log.warn("Tool 执行失败。tool={}, reason={}", toolName, error);
            AgentToolTrace trace = new AgentToolTrace(
                toolName,
                AgentToolStatus.FAILED,
                System.currentTimeMillis() - start,
                request,
                Map.of("fallbackApplied", true),
                null,
                error,
                LocalDateTime.now()
            );
            return new AgentToolResult<>(fallbackData, trace);
        }
    }

    private Object firstValueIgnoreCase(Map<String, Object> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = String.valueOf(value).trim();
        if (!StringUtils.hasText(text)) {
            return null;
        }
        if (!text.matches("^-?\\d+$")) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer parseInt(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String clipText(String text, int maxChars) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String normalized = text.trim();
        int safeMaxChars = Math.max(40, maxChars);
        if (normalized.length() <= safeMaxChars) {
            return normalized;
        }
        return normalized.substring(0, safeMaxChars) + "...";
    }

    private List<Long> safeIdList(Collection<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return List.of();
        }
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        for (Long fileId : fileIds) {
            if (fileId != null && fileId > 0) {
                set.add(fileId);
            }
        }
        if (set.isEmpty()) {
            return List.of();
        }
        return Collections.unmodifiableList(new ArrayList<>(set));
    }

    private String sanitizeError(String message) {
        if (!StringUtils.hasText(message)) {
            return "未知异常";
        }
        String normalized = message.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 200) {
            return normalized;
        }
        return normalized.substring(0, 200) + "...";
    }

    private record ToolPayload<T>(
        T data,
        Map<String, Object> resultSummary,
        String degradeReason
    ) {
        static <T> ToolPayload<T> success(T data, Map<String, Object> summary) {
            return new ToolPayload<>(data, summary == null ? Map.of() : summary, null);
        }

        static <T> ToolPayload<T> degraded(T data, Map<String, Object> summary, String degradeReason) {
            return new ToolPayload<>(data, summary == null ? Map.of() : summary, degradeReason);
        }
    }
}
