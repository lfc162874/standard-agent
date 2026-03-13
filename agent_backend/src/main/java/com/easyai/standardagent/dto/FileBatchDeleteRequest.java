package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 文件批量删除请求。
 *
 * @param fileIds 文件ID列表
 */
public record FileBatchDeleteRequest(
    @NotEmpty(message = "fileIds 不能为空")
    @Size(max = 200, message = "单次最多删除 200 个文件")
    List<@NotNull(message = "fileId 不能为空") Long> fileIds
) {
}
