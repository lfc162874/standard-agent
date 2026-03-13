package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 文件重命名请求。
 *
 * @param fileName 新文件名
 */
public record FileRenameRequest(
    @NotBlank(message = "fileName 不能为空")
    @Size(max = 255, message = "fileName 长度不能超过 255")
    String fileName
) {
}
