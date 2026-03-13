package com.easyai.standardagent.fileparse;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 本地文件存储实现（模拟 OSS 行为）。
 * 按 objectKey 规范保存文件，并返回可追踪的存储地址。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agent.file.storage", name = "provider", havingValue = "local")
public class LocalFileStorageService implements FileStorageService {

    private final FileParseProperties fileParseProperties;

    @Override
    public String upload(String objectKey, MultipartFile file) {
        if (!StringUtils.hasText(objectKey)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "objectKey 不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }

        String safeKey = normalizeKey(objectKey);
        Path target = Paths.get(fileParseProperties.getStorage().getLocalBaseDir(), safeKey);
        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            file.transferTo(target.toFile());
            String url = buildPublicUrl(safeKey);
            log.info("文件存储完成。objectKey={}, url={}", safeKey, url);
            return url;
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存上传文件失败: " + ex.getMessage());
        }
    }

    private String normalizeKey(String objectKey) {
        String key = objectKey.trim().replace("\\", "/");
        while (key.startsWith("/")) {
            key = key.substring(1);
        }
        return key;
    }

    private String buildPublicUrl(String key) {
        String prefix = fileParseProperties.getStorage().getPublicUrlPrefix();
        if (!StringUtils.hasText(prefix)) {
            return key;
        }
        String safePrefix = prefix.endsWith("/") ? prefix : prefix + "/";
        return safePrefix + key;
    }
}
