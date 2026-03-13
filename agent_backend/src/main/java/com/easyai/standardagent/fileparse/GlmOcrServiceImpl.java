package com.easyai.standardagent.fileparse;

import ai.z.openapi.ZhipuAiClient;
import ai.z.openapi.service.layoutparsing.LayoutParsingCreateParams;
import ai.z.openapi.service.layoutparsing.LayoutParsingResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * GLM OCR 实现。
 * 采用智谱官方 Java SDK（ZhipuAiClient）调用布局解析能力。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GlmOcrServiceImpl implements GlmOcrService {

    private final FileParseProperties fileParseProperties;
    private final ObjectMapper objectMapper;

    @Override
    public GlmOcrResult parse(String fileUrl) {
        if (!StringUtils.hasText(fileUrl)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "OCR 文件地址不能为空");
        }
        if (fileParseProperties.getOcr().isMockEnabled()) {
            return mockResult(fileUrl);
        }
        // GLM OCR 需要公网可访问 URL，本地协议地址会导致远端无法拉取文件。
        if (fileUrl.startsWith("local://") || fileUrl.startsWith("file://")) {
            throw new BusinessException(
                ErrorCode.BUSINESS_ERROR,
                "当前文件地址不可被GLM访问，请改用可公网访问的URL（如OSS）或开启 agent.file.ocr.mock-enabled"
            );
        }

        String apiKey = fileParseProperties.getOcr().getApiKey();
        if (!StringUtils.hasText(apiKey)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "GLM OCR API Key 未配置");
        }

        try {
            ZhipuAiClient client = buildClient(apiKey.trim());
            LayoutParsingCreateParams params = LayoutParsingCreateParams.builder()
                .model(fileParseProperties.getOcr().getModel())
                .file(fileUrl)
                .build();
            LayoutParsingResponse response = client.layoutParsing().layoutParsing(params);
            if (response == null) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "GLM OCR 返回空响应对象");
            }
            if (!response.isSuccess()) {
                throw new BusinessException(
                    ErrorCode.BUSINESS_ERROR,
                    "调用 GLM OCR 失败: " + firstNonBlank(response.getMsg(), "未知错误")
                );
            }
            String body = objectMapper.writeValueAsString(response);
            if (!StringUtils.hasText(body)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "GLM OCR 返回空响应");
            }
            return toResult(body);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "调用 GLM OCR 失败: " + ex.getMessage());
        }
    }

    private ZhipuAiClient buildClient(String apiKey) {
        // 对齐官方调用示例：builder.ofZHIPU().apiKey(...)
        return ZhipuAiClient.builder()
            .ofZHIPU()
            .apiKey(apiKey)
            .build();
    }

    private GlmOcrResult toResult(String body) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        String taskId = readText(root, "id");
        String markdown = firstNonBlank(
            readText(root, "md_results"),
            readText(root.path("data"), "md_results")
        );
        String plainContent = firstNonBlank(
            readText(root, "content"),
            readText(root.path("data"), "content"),
            markdown
        );
        Integer pageCount = readInt(root, "page_count");
        if (pageCount == null) {
            pageCount = readInt(root.path("data"), "page_count");
        }
        return new GlmOcrResult(taskId, body, root, markdown, plainContent, pageCount);
    }

    private GlmOcrResult mockResult(String fileUrl) {
        String markdown = """
            # 模拟OCR结果

            文件地址：%s

            1 范围
            本结果来自 mock 模式，用于联调流程验证。

            2 建议
            请在配置 agent.file.ocr.mock-enabled=false 且配置 API Key 后使用真实 OCR 结果。
            """.formatted(fileUrl);
        String raw = "{\"id\":\"mock_task\",\"md_results\":\"mock\"}";
        try {
            JsonNode root = objectMapper.readTree(raw);
            return new GlmOcrResult("mock_task", raw, root, markdown, markdown, 1);
        } catch (Exception ex) {
            log.warn("构建 Mock OCR 结果失败", ex);
            return new GlmOcrResult("mock_task", raw, null, markdown, markdown, 1);
        }
    }

    private String readText(JsonNode node, String fieldName) {
        if (node == null || !StringUtils.hasText(fieldName)) {
            return null;
        }
        JsonNode child = node.path(fieldName);
        if (child.isMissingNode() || child.isNull()) {
            return null;
        }
        String text = child.asText(null);
        return StringUtils.hasText(text) ? text : null;
    }

    private Integer readInt(JsonNode node, String fieldName) {
        if (node == null || !StringUtils.hasText(fieldName)) {
            return null;
        }
        JsonNode child = node.path(fieldName);
        if (child.isMissingNode() || child.isNull()) {
            return null;
        }
        try {
            return child.asInt();
        } catch (Exception ignore) {
            return null;
        }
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
}
