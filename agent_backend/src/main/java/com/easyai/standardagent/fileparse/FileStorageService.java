package com.easyai.standardagent.fileparse;

import org.springframework.web.multipart.MultipartFile;

/**
 * 文件存储服务。
 * 当前默认本地实现，后续可平滑扩展 OSS 实现。
 */
public interface FileStorageService {

    /**
     * 上传文件并返回可追踪访问地址。
     *
     * @param objectKey 业务对象路径（如 /agent-file/2026/03/1001.pdf）
     * @param file 上传文件
     * @return 存储地址（写入 agent_file.oss_url）
     */
    String upload(String objectKey, MultipartFile file);
}

