package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.easyai.standardagent.domain.ConversationFileRel;
import com.easyai.standardagent.repository.ConversationFileRelRepository;
import com.easyai.standardagent.service.ConversationFileRelationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 会话与文件关联服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationFileRelationServiceImpl implements ConversationFileRelationService {

    private static final String DEFAULT_BIND_SOURCE = "AGENT_QUERY";

    private final ConversationFileRelRepository conversationFileRelRepository;

    @Override
    public void bindFiles(Long conversationId, List<Long> fileIds, String bindSource) {
        if (conversationId == null || CollectionUtils.isEmpty(fileIds)) {
            return;
        }
        List<Long> normalizedFileIds = normalizeFileIds(fileIds);
        if (normalizedFileIds.isEmpty()) {
            return;
        }

        List<ConversationFileRel> existingRows = conversationFileRelRepository.selectList(
            new LambdaQueryWrapper<ConversationFileRel>()
                .eq(ConversationFileRel::getConversationId, conversationId)
                .in(ConversationFileRel::getFileId, normalizedFileIds)
        );
        Map<Long, ConversationFileRel> existingMap = existingRows.stream()
            .filter(row -> row != null && row.getFileId() != null)
            .collect(Collectors.toMap(ConversationFileRel::getFileId, Function.identity(), (a, b) -> a));

        LocalDateTime now = LocalDateTime.now();
        String resolvedSource = (bindSource == null || bindSource.isBlank()) ? DEFAULT_BIND_SOURCE : bindSource.trim();
        int inserted = 0;
        int reactivated = 0;

        for (Long fileId : normalizedFileIds) {
            ConversationFileRel existing = existingMap.get(fileId);
            if (existing == null) {
                ConversationFileRel row = new ConversationFileRel();
                row.setConversationId(conversationId);
                row.setFileId(fileId);
                row.setBindSource(resolvedSource);
                row.setCreatedAt(now);
                row.setUpdatedAt(now);
                row.setIsDeleted(0);
                conversationFileRelRepository.insert(row);
                inserted++;
                continue;
            }
            if (existing.getIsDeleted() != null && existing.getIsDeleted() == 1) {
                existing.setIsDeleted(0);
                existing.setBindSource(resolvedSource);
                existing.setUpdatedAt(now);
                conversationFileRelRepository.updateById(existing);
                reactivated++;
            }
        }

        if (inserted > 0 || reactivated > 0) {
            log.info("【会话文件关联】绑定完成。conversationId={}, fileCount={}, inserted={}, reactivated={}",
                conversationId, normalizedFileIds.size(), inserted, reactivated);
        }
    }

    @Override
    public void markDeletedByFileIds(List<Long> fileIds) {
        List<Long> normalizedFileIds = normalizeFileIds(fileIds);
        if (normalizedFileIds.isEmpty()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        conversationFileRelRepository.update(
            null,
            new LambdaUpdateWrapper<ConversationFileRel>()
                .in(ConversationFileRel::getFileId, normalizedFileIds)
                .eq(ConversationFileRel::getIsDeleted, 0)
                .set(ConversationFileRel::getIsDeleted, 1)
                .set(ConversationFileRel::getUpdatedAt, now)
        );
        log.info("【会话文件关联】按文件失效关联完成。fileIds={}", normalizedFileIds);
    }

    private List<Long> normalizeFileIds(List<Long> fileIds) {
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
        return new ArrayList<>(set);
    }
}
