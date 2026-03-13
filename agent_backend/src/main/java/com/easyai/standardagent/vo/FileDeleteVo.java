package com.easyai.standardagent.vo;

/**
 * 文件删除结果。
 *
 * @param fileId 文件ID
 * @param deleted 是否已删除
 */
public record FileDeleteVo(
    Long fileId,
    Boolean deleted
) {
}
