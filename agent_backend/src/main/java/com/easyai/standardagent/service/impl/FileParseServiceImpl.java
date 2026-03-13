package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.AgentFile;
import com.easyai.standardagent.domain.AgentFileContent;
import com.easyai.standardagent.domain.AgentFileParseResult;
import com.easyai.standardagent.domain.AgentVectorChunk;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.fileparse.FileContentParser;
import com.easyai.standardagent.fileparse.FileParseProperties;
import com.easyai.standardagent.fileparse.FileParseStatus;
import com.easyai.standardagent.fileparse.FileParseTaskMessage;
import com.easyai.standardagent.fileparse.FileVectorStatus;
import com.easyai.standardagent.fileparse.FileStorageService;
import com.easyai.standardagent.fileparse.GlmOcrResult;
import com.easyai.standardagent.fileparse.GlmOcrService;
import com.easyai.standardagent.repository.AgentFileContentRepository;
import com.easyai.standardagent.repository.AgentFileParseResultRepository;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.AgentVectorChunkRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.ConversationFileRelationService;
import com.easyai.standardagent.service.FileParseService;
import com.easyai.standardagent.vector.ChunkProcessor;
import com.easyai.standardagent.vector.TextChunk;
import com.easyai.standardagent.vector.VectorChunkDocument;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import com.easyai.standardagent.vector.VectorProperties;
import com.easyai.standardagent.vo.FileInfoVo;
import com.easyai.standardagent.vo.FileBatchDeleteVo;
import com.easyai.standardagent.vo.FileContentItemVo;
import com.easyai.standardagent.vo.FileContentPageVo;
import com.easyai.standardagent.vo.FileDeleteVo;
import com.easyai.standardagent.vo.FileMetadataVo;
import com.easyai.standardagent.vo.FilePageVo;
import com.easyai.standardagent.vo.FileParseResultVo;
import com.easyai.standardagent.vo.FileUploadVo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 文件解析服务实现。
 * 实现上传、解析任务投递、OCR结果入库与向量构建全流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileParseServiceImpl implements FileParseService {

    private static final int KAFKA_SEND_TIMEOUT_SECONDS = 8;
    private static final DateTimeFormatter YEAR_FORMATTER = DateTimeFormatter.ofPattern("yyyy");
    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("MM");

    private final AgentFileRepository agentFileRepository;
    private final AgentFileParseResultRepository agentFileParseResultRepository;
    private final AgentFileContentRepository agentFileContentRepository;
    private final AgentVectorChunkRepository agentVectorChunkRepository;
    private final SysUserRepository sysUserRepository;
    private final FileParseProperties fileParseProperties;
    private final FileStorageService fileStorageService;
    private final GlmOcrService glmOcrService;
    private final FileContentParser fileContentParser;
    private final VectorIndexStore vectorIndexStore;
    private final VectorEmbeddingService vectorEmbeddingService;
    private final VectorProperties vectorProperties;
    private final ChunkProcessor chunkProcessor;
    private final ConversationFileRelationService conversationFileRelationService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public FileUploadVo upload(AuthenticatedUser authenticatedUser, MultipartFile file) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        validateUploadFile(file);

        String extension = resolveExtension(file.getOriginalFilename());
        LocalDateTime now = LocalDateTime.now();

        AgentFile entity = new AgentFile();
        entity.setFileName(safeFileName(file.getOriginalFilename()));
        entity.setFileType(extension.toUpperCase(Locale.ROOT));
        entity.setFileSize(file.getSize());
        entity.setUploadUserId(user.getId());
        entity.setUploadUser(user.getUsername());
        entity.setUploadTime(now);
        // 先写入占位值，避免 agent_file.oss_url 的 NOT NULL 约束导致首插失败。
        // 上传成功后会立即回填为真实 OSS URL。
        entity.setOssUrl("PENDING");
        entity.setParseStatus(FileParseStatus.PENDING.code());
        // 上传阶段仅保存文件，不实际投递解析任务；任务号先占位，便于前端展示最新任务标识。
        entity.setParseTaskNo(buildInitTaskNo());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setIsDeleted(0);
        agentFileRepository.insert(entity);

        String objectKey = buildObjectKey(now, entity.getId(), extension);
        String storageUrl = fileStorageService.upload(objectKey, file);
        entity.setOssUrl(storageUrl);
        entity.setUpdatedAt(LocalDateTime.now());
        agentFileRepository.updateById(entity);
        log.info("【文件上传】上传成功，等待手动触发解析。fileId={}, fileName={}, size={}",
            entity.getId(), entity.getFileName(), entity.getFileSize());
        return toUploadVo(entity);
    }

    @Override
    @Transactional
    public FileUploadVo startParse(AuthenticatedUser authenticatedUser, Long fileId) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        return submitParseTask(file, false);
    }

    @Override
    public FilePageVo page(AuthenticatedUser authenticatedUser, Integer pageNo, Integer pageSize, String keyword) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        int safePageNo = pageNo == null || pageNo < 1 ? 1 : pageNo;
        int safePageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        int offset = (safePageNo - 1) * safePageSize;

        LambdaQueryWrapper<AgentFile> countWrapper = buildFileQueryWrapper(user.getId(), keyword);
        Long total = agentFileRepository.selectCount(countWrapper);
        long safeTotal = total == null ? 0L : total;
        if (safeTotal == 0L || offset >= safeTotal) {
            return new FilePageVo(safePageNo, safePageSize, safeTotal, List.of());
        }

        List<AgentFile> rows = agentFileRepository.selectList(
            buildFileQueryWrapper(user.getId(), keyword)
                .orderByDesc(AgentFile::getUploadTime)
                .orderByDesc(AgentFile::getId)
                .last("limit " + offset + "," + safePageSize)
        );
        Map<Long, AgentFileParseResult> parseResultMap = loadParseResultMap(rows);
        Map<Long, Long> vectorCountMap = loadVectorChunkCountMap(rows);
        Map<Long, Long> contentCountMap = loadContentBlockCountMap(rows);
        List<FileInfoVo> records = rows.stream()
            .map(row -> toFileInfoVo(
                row,
                parseResultMap.get(row.getId()),
                vectorCountMap.getOrDefault(row.getId(), 0L),
                contentCountMap.getOrDefault(row.getId(), 0L)
            ))
            .toList();
        return new FilePageVo(safePageNo, safePageSize, safeTotal, records);
    }

    @Override
    public FileInfoVo detail(AuthenticatedUser authenticatedUser, Long fileId) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        AgentFileParseResult parseResult = agentFileParseResultRepository.selectOne(
            new LambdaQueryWrapper<AgentFileParseResult>()
                .eq(AgentFileParseResult::getFileId, file.getId())
                .eq(AgentFileParseResult::getIsDeleted, 0)
                .last("limit 1")
        );
        long vectorChunkCount = countVectorChunks(file.getId());
        long contentBlockCount = countContentBlocks(file.getId());
        return toFileInfoVo(file, parseResult, vectorChunkCount, contentBlockCount);
    }

    @Override
    @Transactional
    public FileInfoVo rename(AuthenticatedUser authenticatedUser, Long fileId, String fileName) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        if (!StringUtils.hasText(fileName)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "fileName 不能为空");
        }

        String safeName = fileName.trim();
        if (safeName.length() > 255) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "fileName 长度不能超过 255");
        }
        file.setFileName(safeName);
        file.setUpdatedAt(LocalDateTime.now());
        agentFileRepository.updateById(file);
        log.info("【文件维护】文件重命名成功。fileId={}, newName={}", file.getId(), safeName);
        return detail(authenticatedUser, fileId);
    }

    @Override
    @Transactional
    public FileUploadVo retryParse(AuthenticatedUser authenticatedUser, Long fileId) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        if (FileParseStatus.FAILED.code() != safeInt(file.getParseStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前文件不是失败状态，请使用开始解析接口");
        }
        return submitParseTask(file, true);
    }

    @Override
    @Transactional
    public FileDeleteVo delete(AuthenticatedUser authenticatedUser, Long fileId) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        doLogicalDeleteFiles(user.getId(), List.of(file.getId()));
        return new FileDeleteVo(fileId, true);
    }

    @Override
    @Transactional
    public FileBatchDeleteVo batchDelete(AuthenticatedUser authenticatedUser, List<Long> fileIds) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        if (CollectionUtils.isEmpty(fileIds)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "fileIds 不能为空");
        }

        LinkedHashSet<Long> uniqueIds = new LinkedHashSet<>();
        for (Long fileId : fileIds) {
            if (fileId != null) {
                uniqueIds.add(fileId);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "fileIds 不能为空");
        }

        List<Long> idList = new ArrayList<>(uniqueIds);
        List<AgentFile> ownedFiles = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .in(AgentFile::getId, idList)
                .eq(AgentFile::getUploadUserId, user.getId())
                .eq(AgentFile::getIsDeleted, 0)
        );

        List<Long> deletableIds = ownedFiles.stream().map(AgentFile::getId).toList();
        if (deletableIds.isEmpty()) {
            return new FileBatchDeleteVo(idList.size(), 0, List.of(), idList);
        }

        doLogicalDeleteFiles(user.getId(), deletableIds);

        Set<Long> deletedSet = new LinkedHashSet<>(deletableIds);
        List<Long> skippedIds = idList.stream()
            .filter(id -> !deletedSet.contains(id))
            .toList();
        return new FileBatchDeleteVo(idList.size(), deletableIds.size(), deletableIds, skippedIds);
    }

    @Override
    public FileContentPageVo contentPage(
        AuthenticatedUser authenticatedUser,
        Long fileId,
        Integer pageNo,
        Integer pageSize,
        String contentType
    ) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        int safePageNo = pageNo == null || pageNo < 1 ? 1 : pageNo;
        int safePageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        int offset = (safePageNo - 1) * safePageSize;

        LambdaQueryWrapper<AgentFileContent> baseWrapper = new LambdaQueryWrapper<AgentFileContent>()
            .eq(AgentFileContent::getFileId, file.getId())
            .eq(AgentFileContent::getIsDeleted, 0);
        if (StringUtils.hasText(contentType)) {
            baseWrapper.eq(AgentFileContent::getContentType, contentType.trim());
        }

        Long total = agentFileContentRepository.selectCount(baseWrapper);
        long safeTotal = total == null ? 0L : total;
        if (safeTotal == 0L || offset >= safeTotal) {
            return new FileContentPageVo(file.getId(), safePageNo, safePageSize, safeTotal, List.of());
        }

        LambdaQueryWrapper<AgentFileContent> listWrapper = new LambdaQueryWrapper<AgentFileContent>()
            .eq(AgentFileContent::getFileId, file.getId())
            .eq(AgentFileContent::getIsDeleted, 0);
        if (StringUtils.hasText(contentType)) {
            listWrapper.eq(AgentFileContent::getContentType, contentType.trim());
        }
        List<AgentFileContent> rows = agentFileContentRepository.selectList(
            listWrapper.orderByAsc(AgentFileContent::getPageNo)
                .orderByAsc(AgentFileContent::getSortNo)
                .orderByAsc(AgentFileContent::getId)
                .last("limit " + offset + "," + safePageSize)
        );
        List<FileContentItemVo> records = rows.stream()
            .map(this::toContentItemVo)
            .toList();
        return new FileContentPageVo(file.getId(), safePageNo, safePageSize, safeTotal, records);
    }

    @Override
    public FileMetadataVo metadata(AuthenticatedUser authenticatedUser, Long fileId) {
        ensureModuleEnabled();
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        AgentFile file = requireFile(user.getId(), fileId);
        AgentFileParseResult parseResult = agentFileParseResultRepository.selectOne(
            new LambdaQueryWrapper<AgentFileParseResult>()
                .eq(AgentFileParseResult::getFileId, file.getId())
                .eq(AgentFileParseResult::getIsDeleted, 0)
                .last("limit 1")
        );
        if (parseResult == null) {
            return new FileMetadataVo(file.getId(), null, 0, null, null, null, 0L, 0L);
        }
        return new FileMetadataVo(
            file.getId(),
            parseResult.getParseEngine(),
            safeInt(parseResult.getPageCount()),
            parseResult.getParseTime(),
            parseResult.getMdContent(),
            clipText(parseResult.getParseJson(), 10000),
            countContentBlocks(file.getId()),
            countVectorChunks(file.getId())
        );
    }

    /**
     * 逻辑删除文件及其关联数据，并尽力清理向量索引数据。
     */
    private void doLogicalDeleteFiles(Long userId, List<Long> fileIds) {
        if (userId == null || CollectionUtils.isEmpty(fileIds)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<Long> idList = fileIds.stream().filter(id -> id != null).toList();
        if (idList.isEmpty()) {
            return;
        }

        agentFileRepository.update(
            null,
            new LambdaUpdateWrapper<AgentFile>()
                .in(AgentFile::getId, idList)
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getIsDeleted, 0)
                .set(AgentFile::getIsDeleted, 1)
                .set(AgentFile::getUpdatedAt, now)
        );
        agentFileParseResultRepository.update(
            null,
            new LambdaUpdateWrapper<AgentFileParseResult>()
                .in(AgentFileParseResult::getFileId, idList)
                .eq(AgentFileParseResult::getIsDeleted, 0)
                .set(AgentFileParseResult::getIsDeleted, 1)
                .set(AgentFileParseResult::getUpdatedAt, now)
        );
        agentFileContentRepository.update(
            null,
            new LambdaUpdateWrapper<AgentFileContent>()
                .in(AgentFileContent::getFileId, idList)
                .eq(AgentFileContent::getIsDeleted, 0)
                .set(AgentFileContent::getIsDeleted, 1)
                .set(AgentFileContent::getUpdatedAt, now)
        );
        agentVectorChunkRepository.update(
            null,
            new LambdaUpdateWrapper<AgentVectorChunk>()
                .in(AgentVectorChunk::getFileId, idList)
                .eq(AgentVectorChunk::getIsDeleted, 0)
                .set(AgentVectorChunk::getIsDeleted, 1)
                .set(AgentVectorChunk::getUpdatedAt, now)
        );
        conversationFileRelationService.markDeletedByFileIds(idList);

        String indexName = fileParseProperties.getVector().getIndexName();
        for (Long fileId : idList) {
            try {
                vectorIndexStore.deleteBySourceId(indexName, String.valueOf(fileId));
            } catch (Exception ex) {
                log.warn("【文件维护】清理向量索引失败。fileId={}, indexName={}, reason={}",
                    fileId, indexName, ex.getMessage());
            }
        }
        log.info("【文件维护】逻辑删除完成。userId={}, fileIds={}", userId, idList);
    }

    private FileUploadVo submitParseTask(AgentFile file, boolean retryMode) {
        if (FileParseStatus.RUNNING.code() == safeInt(file.getParseStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "文件正在解析中，请稍后重试");
        }
        LocalDateTime now = LocalDateTime.now();
        file.setParseStatus(FileParseStatus.PENDING.code());
        file.setParseError(null);
        file.setParsedAt(null);
        file.setParseTaskNo(buildTaskNo());
        file.setUpdatedAt(now);
        agentFileRepository.updateById(file);

        dispatchParseMessageAfterCommit(new FileParseTaskMessage(file.getId(), file.getParseTaskNo()));
        if (retryMode) {
            log.info("【文件解析重试】已重新提交解析任务。fileId={}, taskNo={}", file.getId(), file.getParseTaskNo());
        } else {
            log.info("【文件解析启动】已提交解析任务。fileId={}, taskNo={}", file.getId(), file.getParseTaskNo());
        }
        return toUploadVo(file);
    }

    @Override
    public void consumeParseTaskMessage(String payload) {
        FileParseTaskMessage message;
        try {
            message = objectMapper.readValue(payload, FileParseTaskMessage.class);
        } catch (Exception ex) {
            log.error("解析文件任务消息失败，payload={}", payload, ex);
            return;
        }
        if (message == null || message.fileId() == null) {
            log.warn("忽略无效文件任务消息，payload={}", payload);
            return;
        }
        runParseTask(message.fileId(), message.taskNo());
    }

    private void runParseTask(Long fileId, String taskNo) {
        AgentFile file = agentFileRepository.selectOne(
            new LambdaQueryWrapper<AgentFile>()
                .eq(AgentFile::getId, fileId)
                .eq(AgentFile::getIsDeleted, 0)
                .last("limit 1")
        );
        if (file == null) {
            log.warn("【文件解析】任务文件不存在。fileId={}, taskNo={}", fileId, taskNo);
            return;
        }

        try {
            updateFileRunning(file);
            log.info("【文件解析-步骤1/5】开始 OCR 解析。fileId={}, taskNo={}, url={}", fileId, taskNo, file.getOssUrl());
            GlmOcrResult ocrResult = glmOcrService.parse(file.getOssUrl());

            log.info("【文件解析-步骤2/5】保存 OCR 原始结果。fileId={}, taskNo={}", fileId, taskNo);
            saveParseResult(file.getId(), ocrResult);

            log.info("【文件解析-步骤3/5】解析并保存结构化内容。fileId={}, taskNo={}", fileId, taskNo);
            List<AgentFileContent> contents = saveStructuredContents(file.getId(), ocrResult);

            log.info("【文件解析-步骤4/5】开始向量分块与入库。fileId={}, taskNo={}", fileId, taskNo);
            rebuildFileVectors(file, ocrResult, contents);

            log.info("【文件解析-步骤5/5】任务完成。fileId={}, taskNo={}", fileId, taskNo);
            markFileSuccess(file);
        } catch (Exception ex) {
            log.error("文件解析任务失败。fileId={}, taskNo={}", fileId, taskNo, ex);
            markFileFailed(file, ex.getMessage());
        }
    }

    private void updateFileRunning(AgentFile file) {
        LocalDateTime now = LocalDateTime.now();
        file.setParseStatus(FileParseStatus.RUNNING.code());
        file.setParseError(null);
        file.setUpdatedAt(now);
        agentFileRepository.updateById(file);
    }

    private void markFileSuccess(AgentFile file) {
        LocalDateTime now = LocalDateTime.now();
        file.setParseStatus(FileParseStatus.SUCCESS.code());
        file.setParseError(null);
        file.setParsedAt(now);
        file.setUpdatedAt(now);
        agentFileRepository.updateById(file);
    }

    private void markFileFailed(AgentFile file, String error) {
        LocalDateTime now = LocalDateTime.now();
        file.setParseStatus(FileParseStatus.FAILED.code());
        file.setParseError(limitError(error));
        file.setUpdatedAt(now);
        agentFileRepository.updateById(file);
    }

    private void saveParseResult(Long fileId, GlmOcrResult ocrResult) {
        LocalDateTime now = LocalDateTime.now();
        AgentFileParseResult existing = agentFileParseResultRepository.selectOne(
            new LambdaQueryWrapper<AgentFileParseResult>()
                .eq(AgentFileParseResult::getFileId, fileId)
                .eq(AgentFileParseResult::getIsDeleted, 0)
                .last("limit 1")
        );
        if (existing == null) {
            AgentFileParseResult entity = new AgentFileParseResult();
            entity.setFileId(fileId);
            entity.setParseEngine("GLM_OCR");
            entity.setParseJson(ocrResult.rawJson());
            entity.setMdContent(ocrResult.markdownContent());
            entity.setPageCount(safeInt(ocrResult.pageCount()));
            entity.setParseTime(now);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            entity.setIsDeleted(0);
            agentFileParseResultRepository.insert(entity);
            return;
        }
        existing.setParseEngine("GLM_OCR");
        existing.setParseJson(ocrResult.rawJson());
        existing.setMdContent(ocrResult.markdownContent());
        existing.setPageCount(safeInt(ocrResult.pageCount()));
        existing.setParseTime(now);
        existing.setUpdatedAt(now);
        agentFileParseResultRepository.updateById(existing);
    }

    private List<AgentFileContent> saveStructuredContents(Long fileId, GlmOcrResult ocrResult) {
        List<AgentFileContent> contents = fileContentParser.parse(fileId, ocrResult);
        agentFileContentRepository.delete(new LambdaQueryWrapper<AgentFileContent>().eq(AgentFileContent::getFileId, fileId));
        if (CollectionUtils.isEmpty(contents)) {
            return List.of();
        }
        for (AgentFileContent content : contents) {
            agentFileContentRepository.insert(content);
        }
        return contents;
    }

    private void rebuildFileVectors(AgentFile file, GlmOcrResult ocrResult, List<AgentFileContent> contents) {
        String text = firstNonBlank(ocrResult.markdownContent(), ocrResult.plainContent());
        if (!StringUtils.hasText(text)) {
            log.warn("文件文本为空，跳过向量化。fileId={}", file.getId());
            agentVectorChunkRepository.delete(new LambdaQueryWrapper<AgentVectorChunk>().eq(AgentVectorChunk::getFileId, file.getId()));
            return;
        }

        String indexName = fileParseProperties.getVector().getIndexName();
        String sourceId = String.valueOf(file.getId());
        vectorIndexStore.ensureIndex(indexName, vectorProperties.getEmbeddingDims());
        vectorIndexStore.deleteBySourceId(indexName, sourceId);

        List<TextChunk> chunks = chunkProcessor.split(text);
        agentVectorChunkRepository.delete(new LambdaQueryWrapper<AgentVectorChunk>().eq(AgentVectorChunk::getFileId, file.getId()));
        if (chunks.isEmpty()) {
            return;
        }

        List<VectorChunkDocument> buffer = new ArrayList<>();
        int batchSize = Math.max(1, vectorProperties.getBatchSize());
        LocalDateTime now = LocalDateTime.now();
        for (TextChunk chunk : chunks) {
            if (chunk == null || !StringUtils.hasText(chunk.content())) {
                continue;
            }
            String docId = "FILE_" + file.getId() + "_" + chunk.chunkIndex();
            float[] vector = vectorEmbeddingService.embed(chunk.content());
            Integer pageNo = inferPageNo(chunk.content(), contents);

            AgentVectorChunk chunkRow = new AgentVectorChunk();
            chunkRow.setFileId(file.getId());
            chunkRow.setChunkText(chunk.content());
            chunkRow.setPageNo(pageNo);
            chunkRow.setVectorId(docId);
            chunkRow.setCreatedAt(now);
            chunkRow.setUpdatedAt(now);
            chunkRow.setIsDeleted(0);
            agentVectorChunkRepository.insert(chunkRow);

            buffer.add(VectorChunkDocument.builder()
                .docId(docId)
                .sourceType("FILE")
                .sourceId(sourceId)
                .chunkIndex(chunk.chunkIndex())
                .title(file.getFileName())
                .content(chunk.content())
                .vector(vector)
                .updatedAt(now)
                .build());

            if (buffer.size() >= batchSize) {
                vectorIndexStore.upsert(indexName, buffer);
                buffer.clear();
            }
        }
        if (!buffer.isEmpty()) {
            vectorIndexStore.upsert(indexName, buffer);
        }
    }

    private Integer inferPageNo(String chunkText, List<AgentFileContent> contents) {
        if (!StringUtils.hasText(chunkText) || CollectionUtils.isEmpty(contents)) {
            return 1;
        }
        String sample = chunkText.length() <= 24 ? chunkText : chunkText.substring(0, 24);
        for (AgentFileContent content : contents) {
            if (content == null || !StringUtils.hasText(content.getContentText())) {
                continue;
            }
            if (content.getContentText().contains(sample)) {
                return safeInt(content.getPageNo());
            }
        }
        return 1;
    }

    private LambdaQueryWrapper<AgentFile> buildFileQueryWrapper(Long userId, String keyword) {
        LambdaQueryWrapper<AgentFile> wrapper = new LambdaQueryWrapper<AgentFile>()
            .eq(AgentFile::getUploadUserId, userId)
            .eq(AgentFile::getIsDeleted, 0);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(AgentFile::getFileName, keyword.trim());
        }
        return wrapper;
    }

    private Map<Long, AgentFileParseResult> loadParseResultMap(List<AgentFile> files) {
        if (CollectionUtils.isEmpty(files)) {
            return Map.of();
        }
        Set<Long> fileIds = files.stream().map(AgentFile::getId).collect(Collectors.toSet());
        List<AgentFileParseResult> parseResults = agentFileParseResultRepository.selectList(
            new LambdaQueryWrapper<AgentFileParseResult>()
                .in(AgentFileParseResult::getFileId, fileIds)
                .eq(AgentFileParseResult::getIsDeleted, 0)
        );
        Map<Long, AgentFileParseResult> map = new HashMap<>();
        for (AgentFileParseResult parseResult : parseResults) {
            map.putIfAbsent(parseResult.getFileId(), parseResult);
        }
        return map;
    }

    private Map<Long, Long> loadVectorChunkCountMap(List<AgentFile> files) {
        if (CollectionUtils.isEmpty(files)) {
            return Map.of();
        }
        Set<Long> fileIds = files.stream().map(AgentFile::getId).collect(Collectors.toSet());
        return groupCountByFileId(
            agentVectorChunkRepository.selectMaps(
                new QueryWrapper<AgentVectorChunk>()
                    .select("file_id", "count(1) as cnt")
                    .in("file_id", fileIds)
                    .eq("is_deleted", 0)
                    .groupBy("file_id")
            )
        );
    }

    private Map<Long, Long> loadContentBlockCountMap(List<AgentFile> files) {
        if (CollectionUtils.isEmpty(files)) {
            return Map.of();
        }
        Set<Long> fileIds = files.stream().map(AgentFile::getId).collect(Collectors.toSet());
        return groupCountByFileId(
            agentFileContentRepository.selectMaps(
                new QueryWrapper<AgentFileContent>()
                    .select("file_id", "count(1) as cnt")
                    .in("file_id", fileIds)
                    .eq("is_deleted", 0)
                    .groupBy("file_id")
            )
        );
    }

    private Map<Long, Long> groupCountByFileId(List<Map<String, Object>> rows) {
        if (CollectionUtils.isEmpty(rows)) {
            return Map.of();
        }
        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            if (row == null || row.isEmpty()) {
                continue;
            }
            Long fileId = toLong(firstValueIgnoreCase(row, "file_id"));
            Long count = toLong(firstValueIgnoreCase(row, "cnt"));
            if (fileId != null) {
                result.put(fileId, count == null ? 0L : count);
            }
        }
        return result;
    }

    private Object firstValueIgnoreCase(Map<String, Object> map, String expectKey) {
        if (map == null || map.isEmpty() || !StringUtils.hasText(expectKey)) {
            return null;
        }
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (entry.getKey() != null && expectKey.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private long countVectorChunks(Long fileId) {
        if (fileId == null) {
            return 0L;
        }
        Long count = agentVectorChunkRepository.selectCount(
            new LambdaQueryWrapper<AgentVectorChunk>()
                .eq(AgentVectorChunk::getFileId, fileId)
                .eq(AgentVectorChunk::getIsDeleted, 0)
        );
        return count == null ? 0L : count;
    }

    private long countContentBlocks(Long fileId) {
        if (fileId == null) {
            return 0L;
        }
        Long count = agentFileContentRepository.selectCount(
            new LambdaQueryWrapper<AgentFileContent>()
                .eq(AgentFileContent::getFileId, fileId)
                .eq(AgentFileContent::getIsDeleted, 0)
        );
        return count == null ? 0L : count;
    }

    private AgentFile requireFile(Long userId, Long fileId) {
        AgentFile file = agentFileRepository.selectOne(
            new LambdaQueryWrapper<AgentFile>()
                .eq(AgentFile::getId, fileId)
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getIsDeleted, 0)
                .last("limit 1")
        );
        if (file == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "文件不存在或无权限访问");
        }
        return file;
    }

    private SysUser requireAuthenticatedUser(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = sysUserRepository.selectById(authenticatedUser.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户已禁用");
        }
        return user;
    }

    private void validateUploadFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        long maxFileSize = Math.max(1L, fileParseProperties.getMaxFileSize());
        if (file.getSize() > maxFileSize) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件大小超过限制，最大 " + maxFileSize + " 字节");
        }
        String extension = resolveExtension(file.getOriginalFilename());
        List<String> allow = fileParseProperties.getAllowedExtensions();
        boolean valid = allow != null && allow.stream().anyMatch(ext -> extension.equalsIgnoreCase(ext));
        if (!valid) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "暂不支持该文件类型: " + extension);
        }
    }

    private String resolveExtension(String fileName) {
        if (!StringUtils.hasText(fileName) || !fileName.contains(".")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件名缺少扩展名");
        }
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1).trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(ext)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "无法识别文件扩展名");
        }
        return ext;
    }

    private String safeFileName(String originalName) {
        if (!StringUtils.hasText(originalName)) {
            return "unknown";
        }
        return originalName.trim();
    }

    private String buildObjectKey(LocalDateTime time, Long fileId, String extension) {
        String prefix = normalizePrefix(fileParseProperties.getStorage().getObjectPrefix());
        String year = YEAR_FORMATTER.format(time);
        String month = MONTH_FORMATTER.format(time);
        return prefix + "/" + year + "/" + month + "/" + fileId + "." + extension;
    }

    private String normalizePrefix(String prefix) {
        if (!StringUtils.hasText(prefix)) {
            return "agent-file";
        }
        String value = prefix.trim().replace("\\", "/");
        while (value.startsWith("/")) {
            value = value.substring(1);
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return StringUtils.hasText(value) ? value : "agent-file";
    }

    private FileUploadVo toUploadVo(AgentFile file) {
        return new FileUploadVo(
            file.getId(),
            file.getFileName(),
            file.getFileType(),
            file.getFileSize(),
            file.getOssUrl(),
            file.getParseStatus(),
            file.getParseTaskNo(),
            file.getUploadTime()
        );
    }

    private FileInfoVo toFileInfoVo(
        AgentFile file,
        AgentFileParseResult parseResult,
        long vectorChunkCount,
        long contentBlockCount
    ) {
        FileParseResultVo parseResultVo = null;
        if (parseResult != null) {
            parseResultVo = new FileParseResultVo(
                parseResult.getParseEngine(),
                parseResult.getPageCount(),
                parseResult.getParseTime(),
                clipText(parseResult.getMdContent(), 500)
            );
        }
        FileParseStatus parseStatus = FileParseStatus.fromCode(file.getParseStatus());
        FileVectorStatus vectorStatus = resolveVectorStatus(parseStatus, vectorChunkCount);
        return new FileInfoVo(
            file.getId(),
            file.getFileName(),
            file.getFileType(),
            file.getFileSize(),
            file.getOssUrl(),
            file.getParseStatus(),
            parseStatus.desc(),
            vectorStatus.code(),
            vectorStatus.desc(),
            vectorChunkCount,
            contentBlockCount,
            file.getParseTaskNo(),
            file.getParseError(),
            file.getUploadTime(),
            file.getParsedAt(),
            parseResultVo
        );
    }

    private FileVectorStatus resolveVectorStatus(FileParseStatus parseStatus, long vectorChunkCount) {
        if (parseStatus == null) {
            return FileVectorStatus.PENDING;
        }
        return switch (parseStatus) {
            case PENDING -> FileVectorStatus.PENDING;
            case RUNNING -> FileVectorStatus.BUILDING;
            case FAILED -> FileVectorStatus.FAILED;
            case SUCCESS -> vectorChunkCount > 0 ? FileVectorStatus.READY : FileVectorStatus.EMPTY;
        };
    }

    private FileContentItemVo toContentItemVo(AgentFileContent content) {
        if (content == null) {
            return null;
        }
        return new FileContentItemVo(
            content.getId(),
            content.getPageNo(),
            content.getContentType(),
            clipText(content.getContentText(), 800),
            clipText(content.getContentJson(), 800),
            content.getSortNo()
        );
    }

    private String clipText(String text, int maxLength) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String value = text.trim();
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...";
    }

    private String buildTaskNo() {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return ("FILE_PARSE_" + random).toUpperCase(Locale.ROOT);
    }

    /**
     * 上传后尚未触发解析时的占位任务号，避免数据库唯一非空约束冲突。
     */
    private String buildInitTaskNo() {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return ("FILE_INIT_" + random).toUpperCase(Locale.ROOT);
    }

    private void dispatchParseMessageAfterCommit(FileParseTaskMessage message) {
        Runnable publishAction = () -> publishParseMessage(message);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publishAction.run();
                }
            });
            return;
        }
        publishAction.run();
    }

    private void publishParseMessage(FileParseTaskMessage message) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException ex) {
            log.error("序列化文件解析任务消息失败。fileId={}", message.fileId(), ex);
            markFileDispatchFailed(message.fileId(), "序列化任务消息失败: " + ex.getMessage());
            return;
        }

        try {
            kafkaTemplate.send(
                    fileParseProperties.getQueue().getTopic(),
                    String.valueOf(message.fileId()),
                    payload
                )
                .get(KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.info("【文件解析任务投递】Kafka 投递成功。fileId={}, taskNo={}, topic={}",
                message.fileId(), message.taskNo(), fileParseProperties.getQueue().getTopic());
        } catch (TimeoutException ex) {
            log.error("发送文件解析任务消息超时。fileId={}", message.fileId(), ex);
            markFileDispatchFailed(message.fileId(), "投递解析任务超时");
        } catch (ExecutionException ex) {
            log.error("发送文件解析任务消息失败。fileId={}", message.fileId(), ex);
            String cause = ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage();
            markFileDispatchFailed(message.fileId(), "投递解析任务失败: " + cause);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("发送文件解析任务消息被中断。fileId={}", message.fileId(), ex);
            markFileDispatchFailed(message.fileId(), "投递解析任务被中断");
        } catch (Exception ex) {
            log.error("发送文件解析任务消息异常。fileId={}", message.fileId(), ex);
            markFileDispatchFailed(message.fileId(), "投递解析任务异常: " + ex.getMessage());
        }
    }

    private void markFileDispatchFailed(Long fileId, String reason) {
        if (fileId == null) {
            return;
        }
        agentFileRepository.update(
            null,
            new LambdaUpdateWrapper<AgentFile>()
                .eq(AgentFile::getId, fileId)
                .eq(AgentFile::getIsDeleted, 0)
                .eq(AgentFile::getParseStatus, FileParseStatus.PENDING.code())
                .set(AgentFile::getParseStatus, FileParseStatus.FAILED.code())
                .set(AgentFile::getParseError, limitError(reason))
                .set(AgentFile::getUpdatedAt, LocalDateTime.now())
        );
    }

    private String limitError(String message) {
        if (!StringUtils.hasText(message)) {
            return null;
        }
        String value = message.trim();
        return value.length() <= 900 ? value : value.substring(0, 900);
    }

    private Integer safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private void ensureModuleEnabled() {
        if (!fileParseProperties.isEnabled()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "文件解析模块未启用");
        }
    }
}
