package com.easyai.standardagent.fileparse;

import com.fasterxml.jackson.databind.JsonNode;
import com.easyai.standardagent.domain.AgentFileContent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 文件结构内容解析器。
 * 将 OCR 原始结果解析为可入库的文档结构行数据。
 */
@Slf4j
@Component
public class FileContentParser {

    /**
     * 将 OCR 结果转换为结构化内容列表。
     */
    public List<AgentFileContent> parse(Long fileId, GlmOcrResult ocrResult) {
        if (fileId == null || ocrResult == null) {
            return List.of();
        }
        JsonNode root = ocrResult.root();
        JsonNode layoutDetails = locateLayoutDetails(root);
        if (layoutDetails != null && layoutDetails.isArray() && !layoutDetails.isEmpty()) {
            return parseFromLayoutArray(fileId, layoutDetails);
        }
        return parseFromMarkdown(fileId, ocrResult.markdownContent());
    }

    private JsonNode locateLayoutDetails(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode direct = root.path("layout_details");
        if (direct.isArray()) {
            return direct;
        }
        JsonNode data = root.path("data");
        JsonNode nested = data.path("layout_details");
        return nested.isArray() ? nested : null;
    }

    private List<AgentFileContent> parseFromLayoutArray(Long fileId, JsonNode layoutDetails) {
        List<AgentFileContent> result = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        int sortNo = 1;
        for (JsonNode item : layoutDetails) {
            String contentText = firstNonBlank(
                text(item, "content"),
                text(item, "text"),
                text(item, "md")
            );
            if (!StringUtils.hasText(contentText)) {
                continue;
            }

            int pageNo = readPageNo(item);
            String contentType = normalizeType(firstNonBlank(
                text(item, "label"),
                text(item, "type"),
                "paragraph"
            ));
            AgentFileContent row = new AgentFileContent();
            row.setFileId(fileId);
            row.setPageNo(pageNo);
            row.setContentType(contentType);
            row.setContentText(contentText.trim());
            row.setContentJson(item.toString());
            row.setSortNo(sortNo++);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setIsDeleted(0);
            result.add(row);
        }
        return result;
    }

    private List<AgentFileContent> parseFromMarkdown(Long fileId, String markdown) {
        if (!StringUtils.hasText(markdown)) {
            return List.of();
        }
        List<AgentFileContent> result = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        String[] blocks = markdown.replace("\r\n", "\n").split("\n\\s*\n");
        int sortNo = 1;
        for (String block : blocks) {
            if (!StringUtils.hasText(block)) {
                continue;
            }
            String text = block.trim();
            String contentType = text.startsWith("#") ? "title" : "paragraph";
            AgentFileContent row = new AgentFileContent();
            row.setFileId(fileId);
            row.setPageNo(1);
            row.setContentType(contentType);
            row.setContentText(text);
            row.setContentJson(null);
            row.setSortNo(sortNo++);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setIsDeleted(0);
            result.add(row);
        }
        return result;
    }

    private String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText(null);
        return StringUtils.hasText(text) ? text : null;
    }

    private int readPageNo(JsonNode item) {
        int pageNo = safeInt(item.path("page_no"), 0);
        if (pageNo <= 0) {
            pageNo = safeInt(item.path("page"), 0);
        }
        if (pageNo <= 0) {
            pageNo = safeInt(item.path("pageNum"), 0);
        }
        return pageNo <= 0 ? 1 : pageNo;
    }

    private int safeInt(JsonNode node, int defaultValue) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return defaultValue;
        }
        try {
            return node.asInt(defaultValue);
        } catch (Exception ex) {
            return defaultValue;
        }
    }

    private String normalizeType(String type) {
        if (!StringUtils.hasText(type)) {
            return "paragraph";
        }
        String value = type.trim().toLowerCase();
        if ("text".equals(value)) {
            return "paragraph";
        }
        return value;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }
}

