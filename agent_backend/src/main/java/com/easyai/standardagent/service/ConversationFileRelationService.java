package com.easyai.standardagent.service;

import java.util.List;

/**
 * 会话与文件关联服务。
 */
public interface ConversationFileRelationService {

    /**
     * 绑定会话与文件关系。
     */
    void bindFiles(Long conversationId, List<Long> fileIds, String bindSource);

    /**
     * 按文件ID逻辑删除关联关系。
     */
    void markDeletedByFileIds(List<Long> fileIds);
}
