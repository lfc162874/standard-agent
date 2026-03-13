package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.Clause;
import com.easyai.standardagent.domain.StandardMetaSync;
import com.easyai.standardagent.domain.VectorBuildTask;
import com.easyai.standardagent.domain.VectorIndexVersion;
import com.easyai.standardagent.dto.VectorAliasSwitchRequest;
import com.easyai.standardagent.dto.VectorBuildRequest;
import com.easyai.standardagent.dto.VectorMetaBatchReindexRequest;
import com.easyai.standardagent.dto.VectorReindexSourceRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.repository.ClauseRepository;
import com.easyai.standardagent.repository.StandardMetaSyncRepository;
import com.easyai.standardagent.repository.VectorBuildTaskRepository;
import com.easyai.standardagent.repository.VectorIndexVersionRepository;
import com.easyai.standardagent.service.VectorMaintenanceService;
import com.easyai.standardagent.vector.ChunkProcessor;
import com.easyai.standardagent.vector.TextChunk;
import com.easyai.standardagent.vector.VectorBuildMode;
import com.easyai.standardagent.vector.VectorBuildTaskMessage;
import com.easyai.standardagent.vector.VectorChunkDocument;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import com.easyai.standardagent.vector.VectorIndexType;
import com.easyai.standardagent.vector.VectorProperties;
import com.easyai.standardagent.vector.VectorSemanticAssembler;
import com.easyai.standardagent.vector.VectorTaskStatus;
import com.easyai.standardagent.vector.VectorVersionStatus;
import com.easyai.standardagent.vo.VectorAliasSwitchVo;
import com.easyai.standardagent.vo.VectorBuildStartVo;
import com.easyai.standardagent.vo.VectorBuildTaskVo;
import com.easyai.standardagent.vo.VectorIndexVersionVo;
import com.easyai.standardagent.vo.VectorMetaSourceItemVo;
import com.easyai.standardagent.vo.VectorMetaSourcePageVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 向量数据维护业务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VectorMaintenanceServiceImpl implements VectorMaintenanceService {

    private final VectorBuildTaskRepository vectorBuildTaskRepository;
    private final VectorIndexVersionRepository vectorIndexVersionRepository;
    private final StandardMetaSyncRepository standardMetaSyncRepository;
    private final ClauseRepository clauseRepository;
    private final VectorSemanticAssembler semanticAssembler;
    private final ChunkProcessor chunkProcessor;
    private final VectorEmbeddingService embeddingService;
    private final VectorIndexStore vectorIndexStore;
    private final VectorProperties vectorProperties;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private static final long KAFKA_SEND_TIMEOUT_SECONDS = 8L;

    @Override
    @Transactional
    public VectorBuildStartVo startBuild(AuthenticatedUser authenticatedUser, VectorBuildRequest request) {
        requireAdmin(authenticatedUser);
        VectorIndexType indexType = VectorIndexType.from(request.indexType());
        VectorBuildMode buildMode = VectorBuildMode.from(request.buildMode());
        boolean autoSwitchAlias = request.autoSwitchAlias() == null || request.autoSwitchAlias();

        VectorIndexVersion currentVersion = getCurrentVersion(indexType);
        String targetIndexName;
        boolean shouldCreateVersionRow;

        if (buildMode == VectorBuildMode.FULL) {
            targetIndexName = generateNextIndexName(indexType);
            shouldCreateVersionRow = true;
        } else if (currentVersion == null) {
            targetIndexName = generateNextIndexName(indexType);
            shouldCreateVersionRow = true;
        } else {
            targetIndexName = currentVersion.getIndexName();
            shouldCreateVersionRow = false;
        }

        LocalDateTime now = LocalDateTime.now();
        String taskNo = buildTaskNo(indexType, buildMode);

        VectorBuildTask task = new VectorBuildTask();
        task.setTaskNo(taskNo);
        task.setIndexType(indexType.name());
        task.setBuildMode(buildMode.name());
        task.setTargetIndexName(targetIndexName);
        task.setStatus(VectorTaskStatus.PENDING.name());
        task.setTotalCount(0L);
        task.setSuccessCount(0L);
        task.setFailCount(0L);
        task.setProgressPercent(0);
        task.setAutoSwitchAlias(autoSwitchAlias ? 1 : 0);
        task.setOperatorUserId(authenticatedUser.getUserId());
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        task.setIsDeleted(0);
        vectorBuildTaskRepository.insert(task);

        if (shouldCreateVersionRow) {
            VectorIndexVersion indexVersion = new VectorIndexVersion();
            indexVersion.setIndexType(indexType.name());
            indexVersion.setIndexName(targetIndexName);
            indexVersion.setAliasName(resolveAliasName(indexType));
            indexVersion.setVersionNo(parseVersionNo(targetIndexName));
            indexVersion.setStatus(VectorVersionStatus.BUILDING.name());
            indexVersion.setIsCurrent(0);
            indexVersion.setDocCount(0L);
            indexVersion.setCreatedAt(now);
            indexVersion.setUpdatedAt(now);
            indexVersion.setIsDeleted(0);
            vectorIndexVersionRepository.insert(indexVersion);
        }

        dispatchBuildMessageAfterCommit(new VectorBuildTaskMessage(
            task.getId(),
            VectorBuildTaskMessage.TYPE_DEFAULT,
            List.of()
        ));
        return new VectorBuildStartVo(taskNo, task.getStatus(), targetIndexName, now);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VectorBuildTaskVo> listTasks(AuthenticatedUser authenticatedUser, String indexType) {
        requireAdmin(authenticatedUser);

        LambdaQueryWrapper<VectorBuildTask> wrapper = new LambdaQueryWrapper<VectorBuildTask>()
            .eq(VectorBuildTask::getIsDeleted, 0)
            .orderByDesc(VectorBuildTask::getCreatedAt)
            .last("limit 100");

        if (StringUtils.hasText(indexType)) {
            VectorIndexType type = VectorIndexType.from(indexType);
            wrapper.eq(VectorBuildTask::getIndexType, type.name());
        }

        return vectorBuildTaskRepository.selectList(wrapper)
            .stream()
            .map(this::toTaskVo)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public VectorBuildTaskVo getTask(AuthenticatedUser authenticatedUser, String taskNo) {
        requireAdmin(authenticatedUser);
        VectorBuildTask task = vectorBuildTaskRepository.selectOne(
            new LambdaQueryWrapper<VectorBuildTask>()
                .eq(VectorBuildTask::getTaskNo, taskNo)
                .eq(VectorBuildTask::getIsDeleted, 0)
                .last("limit 1")
        );
        if (task == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "构建任务不存在: " + taskNo);
        }
        return toTaskVo(task);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VectorIndexVersionVo> listIndexVersions(AuthenticatedUser authenticatedUser, String indexType) {
        requireAdmin(authenticatedUser);

        LambdaQueryWrapper<VectorIndexVersion> wrapper = new LambdaQueryWrapper<VectorIndexVersion>()
            .eq(VectorIndexVersion::getIsDeleted, 0)
            .orderByDesc(VectorIndexVersion::getCreatedAt)
            .last("limit 200");

        if (StringUtils.hasText(indexType)) {
            VectorIndexType type = VectorIndexType.from(indexType);
            wrapper.eq(VectorIndexVersion::getIndexType, type.name());
        }

        return vectorIndexVersionRepository.selectList(wrapper)
            .stream()
            .map(this::toVersionVo)
            .toList();
    }

    @Override
    @Transactional
    public VectorAliasSwitchVo switchAlias(AuthenticatedUser authenticatedUser, VectorAliasSwitchRequest request) {
        requireAdmin(authenticatedUser);
        VectorIndexType indexType = VectorIndexType.from(request.indexType());
        String aliasName = resolveAliasName(indexType);
        String targetIndexName = request.targetIndexName().trim();

        VectorIndexVersion target = vectorIndexVersionRepository.selectOne(
            new LambdaQueryWrapper<VectorIndexVersion>()
                .eq(VectorIndexVersion::getIndexType, indexType.name())
                .eq(VectorIndexVersion::getIndexName, targetIndexName)
                .eq(VectorIndexVersion::getIsDeleted, 0)
                .last("limit 1")
        );
        if (target == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "目标索引版本不存在: " + targetIndexName);
        }

        vectorIndexStore.switchAlias(aliasName, targetIndexName);

        LocalDateTime now = LocalDateTime.now();
        vectorIndexVersionRepository.update(null,
            new UpdateWrapper<VectorIndexVersion>()
                .eq("index_type", indexType.name())
                .eq("is_deleted", 0)
                .set("is_current", 0)
                .set("updated_at", now)
        );

        target.setIsCurrent(1);
        target.setStatus(VectorVersionStatus.READY.name());
        target.setSwitchedAt(now);
        target.setUpdatedAt(now);
        vectorIndexVersionRepository.updateById(target);

        return new VectorAliasSwitchVo(indexType.name(), aliasName, targetIndexName, now);
    }

    @Override
    @Transactional
    public void reindexSource(AuthenticatedUser authenticatedUser, VectorReindexSourceRequest request) {
        requireAdmin(authenticatedUser);

        VectorIndexType indexType = VectorIndexType.from(request.indexType());
        VectorIndexVersion current = getCurrentVersion(indexType);
        if (current == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前索引别名未指向任何版本，请先执行构建任务");
        }

        vectorIndexStore.ensureIndex(current.getIndexName(), vectorProperties.getEmbeddingDims());

        if (indexType == VectorIndexType.META) {
            StandardMetaSync source = standardMetaSyncRepository.selectOne(
                new LambdaQueryWrapper<StandardMetaSync>()
                    .eq(StandardMetaSync::getA001, request.sourceId().trim())
                    .eq(StandardMetaSync::getIsDeleted, 0)
                    .last("limit 1")
            );
            if (source == null) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "元数据不存在: " + request.sourceId());
            }
            upsertMetaSource(current.getIndexName(), source);
        } else {
            Clause source = queryClauseSource(request.sourceId().trim());
            upsertClauseSource(current.getIndexName(), source);
        }

        refreshCurrentDocCount(indexType, current.getIndexName());
    }

    @Override
    @Transactional(readOnly = true)
    public VectorMetaSourcePageVo listMetaSources(AuthenticatedUser authenticatedUser,
                                                  Integer pageNo,
                                                  Integer pageSize,
                                                  String keyword) {
        requireAdmin(authenticatedUser);

        int safePageNo = pageNo == null || pageNo < 1 ? 1 : pageNo;
        int safePageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        int offset = (safePageNo - 1) * safePageSize;

        LambdaQueryWrapper<StandardMetaSync> countWrapper = buildMetaSourceQueryWrapper(keyword);
        Long total = standardMetaSyncRepository.selectCount(countWrapper);
        long safeTotal = total == null ? 0L : total;

        if (safeTotal == 0L || offset >= safeTotal) {
            return new VectorMetaSourcePageVo(safePageNo, safePageSize, safeTotal, List.of());
        }

        LambdaQueryWrapper<StandardMetaSync> pageWrapper = buildMetaSourceQueryWrapper(keyword)
            .orderByDesc(StandardMetaSync::getUpdateTime)
            .orderByDesc(StandardMetaSync::getId)
            .last("limit " + offset + "," + safePageSize);

        List<VectorMetaSourceItemVo> records = standardMetaSyncRepository.selectList(pageWrapper)
            .stream()
            .map(this::toMetaSourceItemVo)
            .toList();

        return new VectorMetaSourcePageVo(safePageNo, safePageSize, safeTotal, records);
    }

    @Override
    @Transactional
    public VectorBuildStartVo reindexMetaBatch(AuthenticatedUser authenticatedUser, VectorMetaBatchReindexRequest request) {
        requireAdmin(authenticatedUser);

        List<String> sourceIds = normalizeSourceIds(request.sourceIds());
        if (sourceIds.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "sourceIds 不能为空");
        }

        VectorIndexVersion currentVersion = ensureCurrentVersionForReindex(VectorIndexType.META);
        String targetIndexName = currentVersion.getIndexName();
        LocalDateTime now = LocalDateTime.now();
        String taskNo = buildTaskNo(VectorIndexType.META, "SELECTIVE");

        VectorBuildTask task = new VectorBuildTask();
        task.setTaskNo(taskNo);
        task.setIndexType(VectorIndexType.META.name());
        task.setBuildMode("SELECTIVE");
        task.setTargetIndexName(targetIndexName);
        task.setStatus(VectorTaskStatus.PENDING.name());
        task.setTotalCount((long) sourceIds.size());
        task.setSuccessCount(0L);
        task.setFailCount(0L);
        task.setProgressPercent(0);
        task.setAutoSwitchAlias(0);
        task.setOperatorUserId(authenticatedUser.getUserId());
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        task.setIsDeleted(0);
        vectorBuildTaskRepository.insert(task);

        log.info(
            "【任务提交】已创建选择性元数据构建任务。taskNo={}, sourceId数量={}, 含义=任务已入库，等待投递Kafka执行",
            taskNo, sourceIds.size()
        );
        if (log.isDebugEnabled()) {
            log.debug("【任务提交明细】taskNo={}, sourceIds={}, 含义=本次勾选的来源ID列表", taskNo, sourceIds);
        }

        // 勾选批量构建异步投递到 Kafka，由消费者执行。
        dispatchBuildMessageAfterCommit(new VectorBuildTaskMessage(
            task.getId(),
            VectorBuildTaskMessage.TYPE_SELECTIVE_META,
            sourceIds
        ));
        return new VectorBuildStartVo(taskNo, task.getStatus(), targetIndexName, now);
    }

    /**
     * 向量任务消息处理入口。
     * 由独立 Kafka Listener 组件调用，避免与事务代理混用造成监听器失效。
     * 消息仅作为调度指令，真实任务状态以数据库任务表为准。
     */
    public void consumeBuildTaskMessage(String payload) {
        VectorBuildTaskMessage message;
        try {
            message = objectMapper.readValue(payload, VectorBuildTaskMessage.class);
        } catch (Exception ex) {
            log.error("解析 Kafka 向量任务消息失败，payload={}", payload, ex);
            return;
        }

        if (message == null || message.taskId() == null) {
            log.warn("忽略无效 Kafka 向量任务消息，payload={}", payload);
            return;
        }

        String taskType = StringUtils.hasText(message.taskType())
            ? message.taskType().trim().toUpperCase(Locale.ROOT)
            : VectorBuildTaskMessage.TYPE_DEFAULT;

        log.info(
            "【Kafka消费】收到向量任务消息。taskId={}, taskType={}, 含义=任务已进入消费者，准备执行",
            message.taskId(), taskType
        );
        if (log.isDebugEnabled()) {
            log.debug("【Kafka消息内容】payload={}, 含义=原始消息体", payload);
        }

        try {
            if (VectorBuildTaskMessage.TYPE_SELECTIVE_META.equals(taskType)) {
                List<String> sourceIds = normalizeSourceIds(message.sourceIds());
                if (sourceIds.isEmpty()) {
                    markTaskDispatchFailed(message.taskId(), "Kafka 消息缺少 sourceIds");
                    return;
                }
                runSelectiveMetaBuildTask(message.taskId(), sourceIds);
                return;
            }
            runBuildTask(message.taskId());
        } catch (Exception ex) {
            log.error("消费 Kafka 向量任务消息失败。taskId={}, taskType={}", message.taskId(), taskType, ex);
            markTaskDispatchFailed(message.taskId(), "Kafka 消费处理失败: " + ex.getMessage());
        }
    }

    private void runSelectiveMetaBuildTask(Long taskId, List<String> sourceIds) {
        VectorBuildTask task = vectorBuildTaskRepository.selectById(taskId);
        if (task == null) {
            log.warn("【选择性构建】未找到任务记录。taskId={}, 含义=任务可能已被删除或数据库未提交", taskId);
            return;
        }

        if (!VectorTaskStatus.PENDING.name().equalsIgnoreCase(task.getStatus())) {
            log.info("跳过非待执行选择性任务。taskNo={}, status={}", task.getTaskNo(), task.getStatus());
            return;
        }

        log.info(
            "【选择性构建-步骤1/6】任务开始执行。taskNo={}, sourceId数量={}, 含义=准备切换任务状态为RUNNING",
            task.getTaskNo(), sourceIds.size()
        );
        LocalDateTime startedAt = LocalDateTime.now();
        updateTaskRunning(task, startedAt);

        try {
            log.info(
                "【选择性构建-步骤2/6】校验并创建目标索引。taskNo={}, indexName={}, embeddingDims={}, 含义=确保向量索引可写入",
                task.getTaskNo(), task.getTargetIndexName(), vectorProperties.getEmbeddingDims()
            );
            vectorIndexStore.ensureIndex(task.getTargetIndexName(), vectorProperties.getEmbeddingDims());

            log.info(
                "【选择性构建-步骤3/6】查询勾选元数据。taskNo={}, 含义=从MySQL加载待构建数据",
                task.getTaskNo()
            );
            List<StandardMetaSync> sourceRows = standardMetaSyncRepository.selectList(
                new LambdaQueryWrapper<StandardMetaSync>()
                    .in(StandardMetaSync::getA001, sourceIds)
                    .eq(StandardMetaSync::getIsDeleted, 0)
            );
            Map<String, StandardMetaSync> sourceMap = sourceRows.stream()
                .filter(item -> StringUtils.hasText(item.getA001()))
                .collect(Collectors.toMap(StandardMetaSync::getA001, item -> item, (a, b) -> a));
            log.info(
                "【选择性构建-步骤3/6】元数据加载完成。taskNo={}, 请求数量={}, 实际命中={}, 含义=命中数小于请求数时表示部分sourceId不存在或已删除",
                task.getTaskNo(), sourceIds.size(), sourceMap.size()
            );

            long totalCount = sourceIds.size();
            long successCount = 0L;
            long failCount = 0L;
            int seq = 0;

            log.info("【选择性构建-步骤4/6】开始逐条向量化。taskNo={}, 含义=逐条组装文本、切片、embedding、写入ES", task.getTaskNo());
            for (String sourceId : sourceIds) {
                seq++;
                if (log.isDebugEnabled()) {
                    log.debug(
                        "【选择性构建-步骤4/6】处理第{}条数据。taskNo={}, sourceId={}, 含义=开始处理单条元数据",
                        seq, task.getTaskNo(), sourceId
                    );
                }
                StandardMetaSync source = sourceMap.get(sourceId);
                if (source == null) {
                    failCount++;
                    log.warn(
                        "【选择性构建-步骤4/6】sourceId未命中。taskNo={}, sourceId={}, 含义=该ID在drms_standard_middle_sync不存在或已删除",
                        task.getTaskNo(), sourceId
                    );
                    updateTaskProgress(task, totalCount, successCount, failCount, null);
                    continue;
                }

                try {
                    upsertMetaSource(task.getTargetIndexName(), source);
                    successCount++;
                    if (log.isDebugEnabled()) {
                        log.debug(
                            "【选择性构建-步骤4/6】单条处理成功。taskNo={}, sourceId={}, 当前进度={}/{}",
                            task.getTaskNo(), sourceId, successCount + failCount, totalCount
                        );
                    }
                } catch (Exception ex) {
                    failCount++;
                    log.warn("选择性元数据向量化失败，taskNo={}, sourceId={}", task.getTaskNo(), sourceId, ex);
                }
                updateTaskProgress(task, totalCount, successCount, failCount, null);
            }

            log.info("【选择性构建-步骤5/6】刷新索引文档计数。taskNo={}, 含义=更新当前索引版本doc_count", task.getTaskNo());
            refreshCurrentDocCount(VectorIndexType.META, task.getTargetIndexName());

            LocalDateTime finishedAt = LocalDateTime.now();
            task.setStatus(VectorTaskStatus.SUCCESS.name());
            task.setTotalCount(totalCount);
            task.setSuccessCount(successCount);
            task.setFailCount(failCount);
            task.setProgressPercent(100);
            task.setFinishedAt(finishedAt);
            task.setUpdatedAt(finishedAt);
            task.setLastError(failCount > 0 ? "选择性重建存在失败项，请关注 successCount/failCount" : null);
            vectorBuildTaskRepository.updateById(task);

            log.info(
                "【选择性构建-步骤6/6】任务完成。taskNo={}, total={}, success={}, fail={}, 含义=任务执行结束，可在任务详情查看结果",
                task.getTaskNo(), totalCount, successCount, failCount
            );
        } catch (Exception ex) {
            LocalDateTime failTime = LocalDateTime.now();
            task.setStatus(VectorTaskStatus.FAILED.name());
            task.setFinishedAt(failTime);
            task.setUpdatedAt(failTime);
            task.setLastError(limitError(ex.getMessage()));
            vectorBuildTaskRepository.updateById(task);
            log.error("【选择性构建】任务失败。taskNo={}, 含义=任务已终止并标记FAILED", task.getTaskNo(), ex);
        }
    }

    private void runBuildTask(Long taskId) {
        VectorBuildTask task = vectorBuildTaskRepository.selectById(taskId);
        if (task == null) {
            log.warn("【全量/增量构建】未找到任务记录。taskId={}, 含义=任务可能已被删除或数据库未提交", taskId);
            return;
        }

        if (!VectorTaskStatus.PENDING.name().equalsIgnoreCase(task.getStatus())) {
            log.info("跳过非待执行构建任务。taskNo={}, status={}", task.getTaskNo(), task.getStatus());
            return;
        }

        LocalDateTime startTime = LocalDateTime.now();
        updateTaskRunning(task, startTime);

        VectorIndexType indexType = VectorIndexType.from(task.getIndexType());
        VectorBuildMode buildMode = VectorBuildMode.from(task.getBuildMode());

        try {
            log.info(
                "【构建任务-步骤1/5】任务开始执行。taskNo={}, indexType={}, buildMode={}, 含义=任务已从PENDING进入RUNNING",
                task.getTaskNo(), indexType.name(), buildMode.name()
            );
            log.info(
                "【构建任务-步骤2/5】校验并创建目标索引。taskNo={}, indexName={}, embeddingDims={}, 含义=确保目标索引可写入",
                task.getTaskNo(), task.getTargetIndexName(), vectorProperties.getEmbeddingDims()
            );
            vectorIndexStore.ensureIndex(task.getTargetIndexName(), vectorProperties.getEmbeddingDims());

            log.info("【构建任务-步骤3/5】开始批量向量化。taskNo={}, 含义=按分页加载数据并向量化写入ES", task.getTaskNo());
            BuildStatistics statistics = (indexType == VectorIndexType.META)
                ? buildMeta(task, buildMode)
                : buildClause(task, buildMode);

            log.info("【构建任务-步骤4/5】统计索引文档并更新任务状态。taskNo={}, 含义=写回总数、成功数、失败数", task.getTaskNo());
            long docCount = vectorIndexStore.count(task.getTargetIndexName());
            LocalDateTime now = LocalDateTime.now();

            task.setStatus(VectorTaskStatus.SUCCESS.name());
            task.setTotalCount(statistics.totalCount());
            task.setSuccessCount(statistics.successCount());
            task.setFailCount(statistics.failCount());
            task.setProgressPercent(100);
            task.setCursorUpdateTime(statistics.cursorTime());
            task.setFinishedAt(now);
            task.setUpdatedAt(now);
            vectorBuildTaskRepository.updateById(task);

            syncVersionStatusAfterSuccess(task, indexType, docCount, now);

            if (task.getAutoSwitchAlias() != null && task.getAutoSwitchAlias() == 1
                && (buildMode == VectorBuildMode.FULL || getCurrentVersion(indexType) == null)) {
                log.info("【构建任务-步骤5/5】执行别名切换。taskNo={}, 含义=将alias切换到本次构建索引", task.getTaskNo());
                switchAliasInternal(indexType, task.getTargetIndexName(), now);
            }

            log.info(
                "【构建任务完成】taskNo={}, indexType={}, buildMode={}, total={}, success={}, fail={}, 含义=任务执行结束",
                task.getTaskNo(), task.getIndexType(), task.getBuildMode(),
                statistics.totalCount(), statistics.successCount(), statistics.failCount()
            );
        } catch (Exception ex) {
            LocalDateTime failTime = LocalDateTime.now();
            task.setStatus(VectorTaskStatus.FAILED.name());
            task.setFinishedAt(failTime);
            task.setUpdatedAt(failTime);
            task.setLastError(limitError(ex.getMessage()));
            vectorBuildTaskRepository.updateById(task);

            syncVersionStatusAfterFailed(task, failTime, ex.getMessage());
            log.error("【构建任务失败】taskNo={}, 含义=任务已标记FAILED", task.getTaskNo(), ex);
        }
    }

    private BuildStatistics buildMeta(VectorBuildTask task, VectorBuildMode buildMode) {
        LocalDateTime cursor = (buildMode == VectorBuildMode.INCREMENTAL)
            ? resolveIncrementalCursor(task.getIndexType())
            : null;

        long total = countMetaSources(cursor);
        long success = 0L;
        long fail = 0L;
        Long lastId = 0L;
        LocalDateTime maxCursor = cursor;
        int pageNo = 0;

        log.info(
            "【META构建】准备开始。taskNo={}, buildMode={}, 预计处理总数={}, 增量游标={}, 含义=total为本次待处理记录数",
            task.getTaskNo(), buildMode.name(), total, cursor
        );

        while (true) {
            List<StandardMetaSync> page = queryMetaPage(lastId, cursor);
            if (page.isEmpty()) {
                break;
            }
            pageNo++;
            if (log.isDebugEnabled()) {
                log.debug(
                    "【META构建】分页读取完成。taskNo={}, 第{}页, 本页数量={}, 含义=开始处理本页数据",
                    task.getTaskNo(), pageNo, page.size()
                );
            }

            for (StandardMetaSync source : page) {
                lastId = source.getId();
                try {
                    upsertMetaSource(task.getTargetIndexName(), source);
                    success++;
                    if (source.getUpdateTime() != null && (maxCursor == null || source.getUpdateTime().isAfter(maxCursor))) {
                        maxCursor = source.getUpdateTime();
                    }
                } catch (Exception ex) {
                    fail++;
                    log.warn("元数据向量化失败，sourceId={}", source.getA001(), ex);
                }
            }

            updateTaskProgress(task, total, success, fail, maxCursor);
            log.info(
                "【META构建】进度更新。taskNo={}, total={}, success={}, fail={}, progress={}%, 含义=success+fail为已处理条数",
                task.getTaskNo(), total, success, fail, task.getProgressPercent()
            );
        }

        return new BuildStatistics(total, success, fail, maxCursor);
    }

    private BuildStatistics buildClause(VectorBuildTask task, VectorBuildMode buildMode) {
        LocalDateTime cursor = (buildMode == VectorBuildMode.INCREMENTAL)
            ? resolveIncrementalCursor(task.getIndexType())
            : null;

        long total = countClauseSources(cursor);
        long success = 0L;
        long fail = 0L;
        Long lastId = 0L;
        LocalDateTime maxCursor = cursor;
        int pageNo = 0;

        log.info(
            "【CLAUSE构建】准备开始。taskNo={}, buildMode={}, 预计处理总数={}, 增量游标={}, 含义=total为本次待处理记录数",
            task.getTaskNo(), buildMode.name(), total, cursor
        );

        while (true) {
            List<Clause> page = queryClausePage(lastId, cursor);
            if (page.isEmpty()) {
                break;
            }
            pageNo++;
            if (log.isDebugEnabled()) {
                log.debug(
                    "【CLAUSE构建】分页读取完成。taskNo={}, 第{}页, 本页数量={}, 含义=开始处理本页数据",
                    task.getTaskNo(), pageNo, page.size()
                );
            }

            for (Clause source : page) {
                lastId = source.getId();
                try {
                    upsertClauseSource(task.getTargetIndexName(), source);
                    success++;
                    if (source.getUpdatedAt() != null && (maxCursor == null || source.getUpdatedAt().isAfter(maxCursor))) {
                        maxCursor = source.getUpdatedAt();
                    }
                } catch (Exception ex) {
                    fail++;
                    log.warn("条款向量化失败，sourceId={}", source.getId(), ex);
                }
            }

            updateTaskProgress(task, total, success, fail, maxCursor);
            log.info(
                "【CLAUSE构建】进度更新。taskNo={}, total={}, success={}, fail={}, progress={}%, 含义=success+fail为已处理条数",
                task.getTaskNo(), total, success, fail, task.getProgressPercent()
            );
        }

        return new BuildStatistics(total, success, fail, maxCursor);
    }

    private void upsertMetaSource(String indexName, StandardMetaSync source) {
        String sourceId = source.getA001();
        if (!StringUtils.hasText(sourceId)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "元数据缺少 a001");
        }

        String assembled = semanticAssembler.assembleMeta(source);
        List<TextChunk> chunks = chunkProcessor.split(assembled);
        if (chunks.isEmpty()) {
            log.warn("【元数据向量化】文本切片为空。sourceId={}, 含义=该条数据未生成有效chunk，已跳过", sourceId);
            return;
        }
        if (log.isDebugEnabled()) {
            log.debug(
                "【元数据向量化】文本拼装与切片完成。sourceId={}, chunk数量={}, 含义=下一步将执行embedding并写入ES",
                sourceId, chunks.size()
            );
        }

        vectorIndexStore.deleteBySourceId(indexName, sourceId);
        batchUpsert(indexName, chunks, VectorIndexType.META, sourceId, safeMetaTitle(source), source.getUpdateTime());
    }

    private void upsertClauseSource(String indexName, Clause source) {
        String sourceId = String.valueOf(source.getId());
        String assembled = semanticAssembler.assembleClause(source);
        List<TextChunk> chunks = chunkProcessor.split(assembled);
        if (chunks.isEmpty()) {
            log.warn("【条款向量化】文本切片为空。sourceId={}, 含义=该条数据未生成有效chunk，已跳过", sourceId);
            return;
        }
        if (log.isDebugEnabled()) {
            log.debug(
                "【条款向量化】文本拼装与切片完成。sourceId={}, chunk数量={}, 含义=下一步将执行embedding并写入ES",
                sourceId, chunks.size()
            );
        }

        vectorIndexStore.deleteBySourceId(indexName, sourceId);
        batchUpsert(indexName, chunks, VectorIndexType.CLAUSE, sourceId, source.getTitle(), source.getUpdatedAt());
    }

    private void batchUpsert(String indexName,
                             List<TextChunk> chunks,
                             VectorIndexType indexType,
                             String sourceId,
                             String title,
                             LocalDateTime updatedAt) {
        int batchSize = Math.max(1, vectorProperties.getBatchSize());
        List<VectorChunkDocument> batch = new ArrayList<>(batchSize);
        int flushRound = 0;

        if (log.isDebugEnabled()) {
            log.debug(
                "【批量写入准备】indexName={}, sourceType={}, sourceId={}, chunk总数={}, batchSize={}, 含义=将按批次写入ES",
                indexName, indexType.name(), sourceId, chunks.size(), batchSize
            );
        }

        for (TextChunk chunk : chunks) {
            float[] vector = embeddingService.embed(chunk.content());
            batch.add(VectorChunkDocument.builder()
                .docId(sourceId + "#" + chunk.chunkIndex())
                .sourceType(indexType.name())
                .sourceId(sourceId)
                .chunkIndex(chunk.chunkIndex())
                .title(title)
                .content(chunk.content())
                .vector(vector)
                .updatedAt(updatedAt)
                .build());

            if (batch.size() >= batchSize) {
                flushRound++;
                if (log.isDebugEnabled()) {
                    log.debug(
                        "【批量写入执行】indexName={}, sourceId={}, 第{}批, 写入条数={}, 含义=执行一次ES bulk upsert",
                        indexName, sourceId, flushRound, batch.size()
                    );
                }
                vectorIndexStore.upsert(indexName, batch);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            flushRound++;
            if (log.isDebugEnabled()) {
                log.debug(
                    "【批量写入执行】indexName={}, sourceId={}, 第{}批(尾批), 写入条数={}, 含义=执行最后一次ES bulk upsert",
                    indexName, sourceId, flushRound, batch.size()
                );
            }
            vectorIndexStore.upsert(indexName, batch);
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "【批量写入完成】indexName={}, sourceId={}, 批次数={}, 含义=该来源数据已完成向量写入",
                indexName, sourceId, flushRound
            );
        }
    }

    private Clause queryClauseSource(String sourceId) {
        if (!StringUtils.hasText(sourceId)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "sourceId 不能为空");
        }

        if (sourceId.chars().allMatch(Character::isDigit)) {
            Clause clause = clauseRepository.selectById(Long.parseLong(sourceId));
            if (clause != null) {
                return clause;
            }
        }

        Clause byClauseNo = clauseRepository.selectOne(
            new LambdaQueryWrapper<Clause>()
                .eq(Clause::getClauseNo, sourceId)
                .eq(Clause::getIsDeleted, 0)
                .last("limit 1")
        );
        if (byClauseNo != null) {
            return byClauseNo;
        }

        throw new BusinessException(ErrorCode.BUSINESS_ERROR, "条款不存在: " + sourceId);
    }

    private long countMetaSources(LocalDateTime cursor) {
        LambdaQueryWrapper<StandardMetaSync> wrapper = new LambdaQueryWrapper<StandardMetaSync>()
            .eq(StandardMetaSync::getIsDeleted, 0);
        if (cursor != null) {
            wrapper.gt(StandardMetaSync::getUpdateTime, cursor);
        }
        Long count = standardMetaSyncRepository.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    private long countClauseSources(LocalDateTime cursor) {
        LambdaQueryWrapper<Clause> wrapper = new LambdaQueryWrapper<Clause>()
            .eq(Clause::getIsDeleted, 0);
        if (cursor != null) {
            wrapper.gt(Clause::getUpdatedAt, cursor);
        }
        Long count = clauseRepository.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    private List<StandardMetaSync> queryMetaPage(Long lastId, LocalDateTime cursor) {
        LambdaQueryWrapper<StandardMetaSync> wrapper = new LambdaQueryWrapper<StandardMetaSync>()
            .eq(StandardMetaSync::getIsDeleted, 0)
            .gt(StandardMetaSync::getId, lastId)
            .orderByAsc(StandardMetaSync::getId)
            .last("limit " + Math.max(1, vectorProperties.getPageSize()));

        if (cursor != null) {
            wrapper.gt(StandardMetaSync::getUpdateTime, cursor);
        }
        return standardMetaSyncRepository.selectList(wrapper);
    }

    private List<Clause> queryClausePage(Long lastId, LocalDateTime cursor) {
        LambdaQueryWrapper<Clause> wrapper = new LambdaQueryWrapper<Clause>()
            .eq(Clause::getIsDeleted, 0)
            .gt(Clause::getId, lastId)
            .orderByAsc(Clause::getId)
            .last("limit " + Math.max(1, vectorProperties.getPageSize()));

        if (cursor != null) {
            wrapper.gt(Clause::getUpdatedAt, cursor);
        }
        return clauseRepository.selectList(wrapper);
    }

    private LambdaQueryWrapper<StandardMetaSync> buildMetaSourceQueryWrapper(String keyword) {
        LambdaQueryWrapper<StandardMetaSync> wrapper = new LambdaQueryWrapper<StandardMetaSync>()
            .eq(StandardMetaSync::getIsDeleted, 0);

        if (StringUtils.hasText(keyword)) {
            String trimmedKeyword = keyword.trim();
            wrapper.and(w -> w.like(StandardMetaSync::getA001, trimmedKeyword)
                .or()
                .like(StandardMetaSync::getA100, trimmedKeyword)
                .or()
                .like(StandardMetaSync::getA298, trimmedKeyword));
        }
        return wrapper;
    }

    private VectorMetaSourceItemVo toMetaSourceItemVo(StandardMetaSync source) {
        return new VectorMetaSourceItemVo(
            source.getA001(),
            source.getA100(),
            resolveMetaName(source),
            source.getUpdateTime()
        );
    }

    private String resolveMetaName(StandardMetaSync source) {
        if (StringUtils.hasText(source.getA298())) {
            return source.getA298().trim();
        }
        if (StringUtils.hasText(source.getA301())) {
            return source.getA301().trim();
        }
        if (StringUtils.hasText(source.getA100())) {
            return source.getA100().trim();
        }
        return source.getA001();
    }

    private List<String> normalizeSourceIds(List<String> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String sourceId : sourceIds) {
            if (sourceId == null) {
                continue;
            }
            String trimmed = sourceId.trim();
            if (StringUtils.hasText(trimmed)) {
                unique.add(trimmed);
            }
        }
        return new ArrayList<>(unique);
    }

    private VectorIndexVersion ensureCurrentVersionForReindex(VectorIndexType indexType) {
        VectorIndexVersion current = getCurrentVersion(indexType);
        if (current != null) {
            return current;
        }

        String targetIndexName = generateNextIndexName(indexType);
        vectorIndexStore.ensureIndex(targetIndexName, vectorProperties.getEmbeddingDims());

        LocalDateTime now = LocalDateTime.now();
        String aliasName = resolveAliasName(indexType);

        vectorIndexVersionRepository.update(null,
            new UpdateWrapper<VectorIndexVersion>()
                .eq("index_type", indexType.name())
                .eq("is_deleted", 0)
                .set("is_current", 0)
                .set("updated_at", now)
        );

        VectorIndexVersion version = new VectorIndexVersion();
        version.setIndexType(indexType.name());
        version.setIndexName(targetIndexName);
        version.setAliasName(aliasName);
        version.setVersionNo(parseVersionNo(targetIndexName));
        version.setStatus(VectorVersionStatus.READY.name());
        version.setIsCurrent(1);
        version.setDocCount(0L);
        version.setSwitchedAt(now);
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        version.setIsDeleted(0);
        vectorIndexVersionRepository.insert(version);

        vectorIndexStore.switchAlias(aliasName, targetIndexName);
        return version;
    }

    private void updateTaskRunning(VectorBuildTask task, LocalDateTime startedAt) {
        task.setStatus(VectorTaskStatus.RUNNING.name());
        task.setStartedAt(startedAt);
        task.setUpdatedAt(startedAt);
        vectorBuildTaskRepository.updateById(task);
    }

    private void updateTaskProgress(VectorBuildTask task,
                                    long total,
                                    long success,
                                    long fail,
                                    LocalDateTime cursorTime) {
        int progress = (total <= 0)
            ? (success + fail > 0 ? 99 : 0)
            : (int) Math.min(99L, ((success + fail) * 100L / total));

        task.setTotalCount(total);
        task.setSuccessCount(success);
        task.setFailCount(fail);
        task.setProgressPercent(progress);
        task.setCursorUpdateTime(cursorTime);
        task.setUpdatedAt(LocalDateTime.now());
        vectorBuildTaskRepository.updateById(task);
    }

    private void syncVersionStatusAfterSuccess(VectorBuildTask task,
                                               VectorIndexType indexType,
                                               long docCount,
                                               LocalDateTime now) {
        VectorIndexVersion version = vectorIndexVersionRepository.selectOne(
            new LambdaQueryWrapper<VectorIndexVersion>()
                .eq(VectorIndexVersion::getIndexType, indexType.name())
                .eq(VectorIndexVersion::getIndexName, task.getTargetIndexName())
                .eq(VectorIndexVersion::getIsDeleted, 0)
                .last("limit 1")
        );
        if (version != null) {
            version.setStatus(VectorVersionStatus.READY.name());
            version.setDocCount(docCount);
            version.setUpdatedAt(now);
            vectorIndexVersionRepository.updateById(version);
        }
    }

    private void syncVersionStatusAfterFailed(VectorBuildTask task, LocalDateTime failTime, String error) {
        VectorIndexVersion version = vectorIndexVersionRepository.selectOne(
            new LambdaQueryWrapper<VectorIndexVersion>()
                .eq(VectorIndexVersion::getIndexType, task.getIndexType())
                .eq(VectorIndexVersion::getIndexName, task.getTargetIndexName())
                .eq(VectorIndexVersion::getIsDeleted, 0)
                .last("limit 1")
        );
        if (version != null) {
            version.setStatus(VectorVersionStatus.FAILED.name());
            version.setRemark(limitError(error));
            version.setUpdatedAt(failTime);
            vectorIndexVersionRepository.updateById(version);
        }
    }

    private void switchAliasInternal(VectorIndexType indexType, String targetIndexName, LocalDateTime now) {
        String aliasName = resolveAliasName(indexType);
        vectorIndexStore.switchAlias(aliasName, targetIndexName);

        vectorIndexVersionRepository.update(null,
            new UpdateWrapper<VectorIndexVersion>()
                .eq("index_type", indexType.name())
                .eq("is_deleted", 0)
                .set("is_current", 0)
                .set("updated_at", now)
        );

        VectorIndexVersion target = vectorIndexVersionRepository.selectOne(
            new LambdaQueryWrapper<VectorIndexVersion>()
                .eq(VectorIndexVersion::getIndexType, indexType.name())
                .eq(VectorIndexVersion::getIndexName, targetIndexName)
                .eq(VectorIndexVersion::getIsDeleted, 0)
                .last("limit 1")
        );
        if (target != null) {
            target.setIsCurrent(1);
            target.setSwitchedAt(now);
            target.setUpdatedAt(now);
            vectorIndexVersionRepository.updateById(target);
        }
    }

    private void refreshCurrentDocCount(VectorIndexType indexType, String indexName) {
        long count = vectorIndexStore.count(indexName);
        vectorIndexVersionRepository.update(null,
            new UpdateWrapper<VectorIndexVersion>()
                .eq("index_type", indexType.name())
                .eq("index_name", indexName)
                .eq("is_deleted", 0)
                .set("doc_count", count)
                .set("updated_at", LocalDateTime.now())
        );
    }

    private LocalDateTime resolveIncrementalCursor(String indexType) {
        VectorBuildTask latestSuccessTask = vectorBuildTaskRepository.selectOne(
            new LambdaQueryWrapper<VectorBuildTask>()
                .eq(VectorBuildTask::getIndexType, indexType)
                .eq(VectorBuildTask::getStatus, VectorTaskStatus.SUCCESS.name())
                .eq(VectorBuildTask::getIsDeleted, 0)
                .orderByDesc(VectorBuildTask::getFinishedAt)
                .last("limit 1")
        );
        return latestSuccessTask == null ? null : latestSuccessTask.getCursorUpdateTime();
    }

    private VectorIndexVersion getCurrentVersion(VectorIndexType indexType) {
        return vectorIndexVersionRepository.selectOne(
            new LambdaQueryWrapper<VectorIndexVersion>()
                .eq(VectorIndexVersion::getIndexType, indexType.name())
                .eq(VectorIndexVersion::getIsCurrent, 1)
                .eq(VectorIndexVersion::getIsDeleted, 0)
                .last("limit 1")
        );
    }

    private String generateNextIndexName(VectorIndexType indexType) {
        LambdaQueryWrapper<VectorIndexVersion> wrapper = new LambdaQueryWrapper<VectorIndexVersion>()
            .eq(VectorIndexVersion::getIndexType, indexType.name())
            .eq(VectorIndexVersion::getIsDeleted, 0)
            .orderByDesc(VectorIndexVersion::getVersionNo)
            .last("limit 1");
        VectorIndexVersion latest = vectorIndexVersionRepository.selectOne(wrapper);

        int nextVersion = latest == null || latest.getVersionNo() == null ? 1 : (latest.getVersionNo() + 1);
        String prefix = (indexType == VectorIndexType.META)
            ? vectorProperties.getIndex().getMetaPrefix()
            : vectorProperties.getIndex().getClausePrefix();
        return prefix + nextVersion;
    }

    private String resolveAliasName(VectorIndexType indexType) {
        return (indexType == VectorIndexType.META)
            ? vectorProperties.getIndex().getMetaAlias()
            : vectorProperties.getIndex().getClauseAlias();
    }

    private String safeMetaTitle(StandardMetaSync source) {
        if (StringUtils.hasText(source.getA298())) {
            return source.getA298().trim();
        }
        if (StringUtils.hasText(source.getA100())) {
            return source.getA100().trim();
        }
        return source.getA001();
    }

    private int parseVersionNo(String indexName) {
        int suffixPos = indexName.lastIndexOf('v');
        if (suffixPos < 0 || suffixPos == indexName.length() - 1) {
            return 1;
        }
        try {
            return Integer.parseInt(indexName.substring(suffixPos + 1));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    private String buildTaskNo(VectorIndexType indexType, VectorBuildMode buildMode) {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return (indexType.name() + "_" + buildMode.name() + "_" + random).toUpperCase(Locale.ROOT);
    }

    private String buildTaskNo(VectorIndexType indexType, String buildMode) {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return (indexType.name() + "_" + buildMode + "_" + random).toUpperCase(Locale.ROOT);
    }

    private void dispatchBuildMessageAfterCommit(VectorBuildTaskMessage message) {
        Runnable publishAction = () -> publishBuildMessage(message);

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "【Kafka投递准备】检测到事务中，已注册afterCommit回调。taskId={}, 含义=事务提交后才会真正发送Kafka消息",
                    message.taskId()
                );
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    log.info("【Kafka投递准备】afterCommit已触发。taskId={}, 含义=开始投递Kafka消息", message.taskId());
                    publishAction.run();
                }
            });
            return;
        }
        log.info("【Kafka投递准备】无事务上下文，立即投递Kafka消息。taskId={}", message.taskId());
        publishAction.run();
    }

    private void publishBuildMessage(VectorBuildTaskMessage message) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException ex) {
            log.error("序列化 Kafka 向量任务消息失败。taskId={}", message.taskId(), ex);
            markTaskDispatchFailed(message.taskId(), "序列化 Kafka 消息失败: " + ex.getMessage());
            return;
        }

        log.info(
            "【Kafka投递开始】taskId={}, topic={}, 超时={}秒, 含义=正在等待Kafka ACK",
            message.taskId(), vectorProperties.getQueue().getTopic(), KAFKA_SEND_TIMEOUT_SECONDS
        );
        try {
            var sendResult = kafkaTemplate.send(
                    vectorProperties.getQueue().getTopic(),
                    String.valueOf(message.taskId()),
                    payload
                )
                .get(KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (sendResult != null && sendResult.getRecordMetadata() != null) {
                log.info(
                    "【Kafka投递成功】taskId={}, topic={}, partition={}, offset={}, 含义=任务消息已进入Kafka队列",
                    message.taskId(),
                    sendResult.getRecordMetadata().topic(),
                    sendResult.getRecordMetadata().partition(),
                    sendResult.getRecordMetadata().offset()
                );
            } else {
                log.warn("【Kafka投递】未获取到RecordMetadata。taskId={}, 含义=消息可能已发送但缺少确认元数据", message.taskId());
            }
        } catch (TimeoutException ex) {
            log.error("发送 Kafka 向量任务消息超时。taskId={}", message.taskId(), ex);
            markTaskDispatchFailed(message.taskId(), "发送 Kafka 消息超时，请检查Kafka可用性");
        } catch (ExecutionException ex) {
            log.error("发送 Kafka 向量任务消息执行异常。taskId={}", message.taskId(), ex);
            String causeMessage = ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage();
            markTaskDispatchFailed(message.taskId(), "发送 Kafka 消息失败: " + causeMessage);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("发送 Kafka 向量任务消息被中断。taskId={}", message.taskId(), ex);
            markTaskDispatchFailed(message.taskId(), "发送 Kafka 消息被中断");
        } catch (RuntimeException ex) {
            log.error("发送 Kafka 向量任务消息异常。taskId={}", message.taskId(), ex);
            markTaskDispatchFailed(message.taskId(), "发送 Kafka 消息异常: " + ex.getMessage());
        }
    }

    private void markTaskDispatchFailed(Long taskId, String reason) {
        VectorBuildTask task = vectorBuildTaskRepository.selectById(taskId);
        if (task == null) {
            return;
        }
        if (!VectorTaskStatus.PENDING.name().equalsIgnoreCase(task.getStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        task.setStatus(VectorTaskStatus.FAILED.name());
        task.setFinishedAt(now);
        task.setUpdatedAt(now);
        task.setLastError(limitError(reason));
        vectorBuildTaskRepository.updateById(task);
    }

    private String limitError(String error) {
        if (!StringUtils.hasText(error)) {
            return null;
        }
        return error.length() <= 1800 ? error : error.substring(0, 1800);
    }

    private void requireAdmin(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (!"ADMIN".equalsIgnoreCase(authenticatedUser.getRoleCode())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅管理员可执行向量数据维护操作");
        }
    }

    private VectorBuildTaskVo toTaskVo(VectorBuildTask task) {
        return new VectorBuildTaskVo(
            task.getTaskNo(),
            task.getIndexType(),
            task.getBuildMode(),
            task.getTargetIndexName(),
            task.getStatus(),
            task.getTotalCount(),
            task.getSuccessCount(),
            task.getFailCount(),
            task.getProgressPercent(),
            task.getStartedAt(),
            task.getFinishedAt(),
            task.getLastError(),
            task.getCreatedAt()
        );
    }

    private VectorIndexVersionVo toVersionVo(VectorIndexVersion version) {
        return new VectorIndexVersionVo(
            version.getIndexType(),
            version.getIndexName(),
            version.getAliasName(),
            version.getVersionNo(),
            version.getStatus(),
            version.getIsCurrent(),
            version.getDocCount(),
            version.getSwitchedAt(),
            version.getCreatedAt()
        );
    }

    private record BuildStatistics(long totalCount, long successCount, long failCount, LocalDateTime cursorTime) {
    }
}
