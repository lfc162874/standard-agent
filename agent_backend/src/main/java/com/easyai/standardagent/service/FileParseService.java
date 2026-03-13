package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.vo.FileBatchDeleteVo;
import com.easyai.standardagent.vo.FileContentPageVo;
import com.easyai.standardagent.vo.FileDeleteVo;
import com.easyai.standardagent.vo.FileInfoVo;
import com.easyai.standardagent.vo.FileMetadataVo;
import com.easyai.standardagent.vo.FilePageVo;
import com.easyai.standardagent.vo.FileUploadVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文件解析服务。
 */
public interface FileParseService {

    /**
     * 上传文件到存储（不自动触发解析）。
     */
    FileUploadVo upload(AuthenticatedUser authenticatedUser, MultipartFile file);

    /**
     * 手动提交解析任务。
     */
    FileUploadVo startParse(AuthenticatedUser authenticatedUser, Long fileId);

    /**
     * 分页查询文件列表。
     */
    FilePageVo page(AuthenticatedUser authenticatedUser, Integer pageNo, Integer pageSize, String keyword);

    /**
     * 查询文件详情。
     */
    FileInfoVo detail(AuthenticatedUser authenticatedUser, Long fileId);

    /**
     * 文件重命名。
     */
    FileInfoVo rename(AuthenticatedUser authenticatedUser, Long fileId, String fileName);

    /**
     * 重试解析任务。
     */
    FileUploadVo retryParse(AuthenticatedUser authenticatedUser, Long fileId);

    /**
     * 删除文件（逻辑删除）。
     */
    FileDeleteVo delete(AuthenticatedUser authenticatedUser, Long fileId);

    /**
     * 批量删除文件（逻辑删除）。
     */
    FileBatchDeleteVo batchDelete(AuthenticatedUser authenticatedUser, List<Long> fileIds);

    /**
     * 分页查询文件结构化内容。
     */
    FileContentPageVo contentPage(
        AuthenticatedUser authenticatedUser,
        Long fileId,
        Integer pageNo,
        Integer pageSize,
        String contentType
    );

    /**
     * 查询文件解析元数据详情。
     */
    FileMetadataVo metadata(AuthenticatedUser authenticatedUser, Long fileId);

    /**
     * Kafka 消息消费入口。
     */
    void consumeParseTaskMessage(String payload);
}
