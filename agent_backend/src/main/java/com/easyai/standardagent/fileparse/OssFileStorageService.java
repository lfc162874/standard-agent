package com.easyai.standardagent.fileparse;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.PutObjectRequest;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;

/**
 * 阿里云 OSS 文件存储实现。
 * 将文件上传到 OSS，并返回可用于后续 OCR 的文件 URL。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agent.file.storage", name = "provider", havingValue = "oss", matchIfMissing = true)
public class OssFileStorageService implements FileStorageService {

    private final FileParseProperties fileParseProperties;

    @Override
    public String upload(String objectKey, MultipartFile file) {
        if (!StringUtils.hasText(objectKey)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "objectKey 不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }

        FileParseProperties.Storage storage = fileParseProperties.getStorage();
        String endpoint = requireText(storage.getEndpoint(), "OSS endpoint 未配置");
        String bucketName = requireText(storage.getBucketName(), "OSS bucket-name 未配置");
        String accessKeyId = requireText(storage.getAccessKeyId(), "OSS access-key-id 未配置");
        String accessKeySecret = requireText(storage.getAccessKeySecret(), "OSS access-key-secret 未配置");
        String safeKey = normalizeKey(objectKey);

        OSS ossClient = null;
        try {
            ossClient = buildOssClient(endpoint, accessKeyId, accessKeySecret, storage.getSecurityToken());

            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(file.getSize());
            if (StringUtils.hasText(file.getContentType())) {
                metadata.setContentType(file.getContentType());
            }

            try (InputStream inputStream = file.getInputStream()) {
                PutObjectRequest request = new PutObjectRequest(bucketName, safeKey, inputStream, metadata);
                ossClient.putObject(request);
            }

            String url = buildPublicUrl(storage, bucketName, endpoint, safeKey);
            log.info("【OSS上传完成】bucket={}, objectKey={}, url={}", bucketName, safeKey, url);
            return url;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传文件到OSS失败: " + ex.getMessage());
        } finally {
            if (ossClient != null) {
                ossClient.shutdown();
            }
        }
    }

    private OSS buildOssClient(String endpoint, String accessKeyId, String accessKeySecret, String securityToken) {
        OSSClientBuilder builder = new OSSClientBuilder();
        if (StringUtils.hasText(securityToken)) {
            return builder.build(endpoint, accessKeyId, accessKeySecret, securityToken.trim());
        }
        return builder.build(endpoint, accessKeyId, accessKeySecret);
    }

    private String buildPublicUrl(FileParseProperties.Storage storage, String bucketName, String endpoint, String key) {
        // 若配置了自定义公网域名，优先使用该前缀。
        if (StringUtils.hasText(storage.getPublicUrlPrefix())) {
            return joinUrl(storage.getPublicUrlPrefix().trim(), key);
        }

        String endpointValue = endpoint.trim();
        endpointValue = endpointValue.replaceFirst("^https?://", "");
        String prefix = "https://" + bucketName + "." + endpointValue;
        return joinUrl(prefix, key);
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
