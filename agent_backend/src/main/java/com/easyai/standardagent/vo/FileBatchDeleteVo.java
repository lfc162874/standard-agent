package com.easyai.standardagent.vo;

import java.util.List;

/**
 * 文件批量删除结果。
 *
 * @param requestedCount 请求删除数量
 * @param deletedCount 实际删除数量
 * @param deletedFileIds 已删除文件ID
 * @param skippedFileIds 跳过文件ID（不存在或无权限）
 */
public record FileBatchDeleteVo(
    Integer requestedCount,
    Integer deletedCount,
    List<Long> deletedFileIds,
    List<Long> skippedFileIds
) {
}
