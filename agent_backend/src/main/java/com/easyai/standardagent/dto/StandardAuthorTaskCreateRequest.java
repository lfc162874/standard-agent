package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 标准编写任务创建请求。
 *
 * @param topic 标准主题
 * @param industry 行业
 * @param standardType 标准类型
 * @param conversationId 关联会话ID（可选）
 * @param fileIds 指定文件范围（可选）
 * @param mode 运行模式（AUTO/MANUAL）
 * @param autoExportWord 是否自动导出Word
 */
public record StandardAuthorTaskCreateRequest(
    @NotBlank(message = "topic 不能为空")
    @Size(max = 255, message = "topic 长度不能超过 255")
    String topic,

    @NotBlank(message = "industry 不能为空")
    @Size(max = 128, message = "industry 长度不能超过 128")
    String industry,

    @NotBlank(message = "standardType 不能为空")
    @Size(max = 64, message = "standardType 长度不能超过 64")
    String standardType,

    Long conversationId,

    List<Long> fileIds,

    @Size(max = 32, message = "mode 长度不能超过 32")
    String mode,

    Boolean autoExportWord
) {
}
