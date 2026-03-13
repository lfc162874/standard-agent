package com.easyai.standardagent.standardauthoring;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.PutObjectRequest;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.fileparse.FileParseProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 标准编写导出文件存储服务。
 * 复用 agent.file.storage 配置，支持 OSS 与 local 两种落盘方式。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StandardAuthoringExportStorage {

    private final FileParseProperties fileParseProperties;

    /**
     * 上传导出文档。
     */
    public String upload(String objectKey, byte[] bytes) {
        if (!StringUtils.hasText(objectKey)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "objectKey 不能为空");
        }
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "导出内容不能为空");
        }

        FileParseProperties.Storage storage = fileParseProperties.getStorage();
        String provider = storage.getProvider() == null ? "oss" : storage.getProvider().trim().toLowerCase();
        String safeKey = normalizeKey(objectKey);

        if ("local".equals(provider)) {
            return saveToLocal(storage, safeKey, bytes);
        }
        return saveToOss(storage, safeKey, bytes);
    }

    private String saveToLocal(FileParseProperties.Storage storage, String objectKey, byte[] bytes) {
        try {
            Path target = Paths.get(storage.getLocalBaseDir(), objectKey);
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.write(target, bytes);
            String url = buildLocalUrl(storage, objectKey);
            log.info("【标准导出-本地上传成功】objectKey={}, url={}", objectKey, url);
            return url;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "本地保存导出文件失败: " + ex.getMessage());
        }
    }

    private String saveToOss(FileParseProperties.Storage storage, String objectKey, byte[] bytes) {
        String endpoint = requireText(storage.getEndpoint(), "OSS endpoint 未配置");
        String bucketName = requireText(storage.getBucketName(), "OSS bucket-name 未配置");
        String accessKeyId = requireText(storage.getAccessKeyId(), "OSS access-key-id 未配置");
        String accessKeySecret = requireText(storage.getAccessKeySecret(), "OSS access-key-secret 未配置");

        OSS ossClient = null;
        try {
            OSSClientBuilder builder = new OSSClientBuilder();
            if (StringUtils.hasText(storage.getSecurityToken())) {
                ossClient = builder.build(endpoint, accessKeyId, accessKeySecret, storage.getSecurityToken().trim());
            } else {
                ossClient = builder.build(endpoint, accessKeyId, accessKeySecret);
            }

            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(bytes.length);
            metadata.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

            try (InputStream inputStream = new ByteArrayInputStream(bytes)) {
                PutObjectRequest request = new PutObjectRequest(bucketName, objectKey, inputStream, metadata);
                ossClient.putObject(request);
            }

            String url = buildOssPublicUrl(storage, bucketName, endpoint, objectKey);
            log.info("【标准导出-OSS上传成功】bucket={}, objectKey={}, url={}", bucketName, objectKey, url);
            return url;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "OSS 上传导出文件失败: " + ex.getMessage());
        } finally {
            if (ossClient != null) {
                ossClient.shutdown();
            }
        }
    }

    private String buildLocalUrl(FileParseProperties.Storage storage, String objectKey) {
        if (!StringUtils.hasText(storage.getPublicUrlPrefix())) {
            return objectKey;
        }
        return joinUrl(storage.getPublicUrlPrefix().trim(), objectKey);
    }

    private String buildOssPublicUrl(FileParseProperties.Storage storage, String bucketName, String endpoint, String key) {
        if (StringUtils.hasText(storage.getPublicUrlPrefix())) {
            return joinUrl(storage.getPublicUrlPrefix().trim(), key);
        }
        String endpointValue = endpoint.trim().replaceFirst("^https?://", "");
        return "https://" + bucketName + "." + endpointValue + "/" + key;
    }

    private String joinUrl(String prefix, String key) {
        String left = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
        String right = key.startsWith("/") ? key.substring(1) : key;
        return left + "/" + right;
    }

    private String normalizeKey(String objectKey) {
        String key = objectKey.trim().replace("\\", "/");
        while (key.startsWith("/")) {
            key = key.substring(1);
        }
        return key;
    }

    private String requireText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, message);
        }
        return value.trim();
    }
}
