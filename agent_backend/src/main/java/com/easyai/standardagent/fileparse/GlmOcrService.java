package com.easyai.standardagent.fileparse;

/**
 * GLM OCR 服务。
 */
public interface GlmOcrService {

    /**
     * 按文件 URL 调用 GLM OCR 并返回结构化结果。
     */
    GlmOcrResult parse(String fileUrl);
}

