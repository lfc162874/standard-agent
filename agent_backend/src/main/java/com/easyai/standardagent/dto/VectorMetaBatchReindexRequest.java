package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 元数据批量重建请求。
 *
 * @param sourceIds 需要重建的元数据来源ID列表（对应 drms_standard_middle_sync.a001）
 */
public record VectorMetaBatchReindexRequest(
    @NotEmpty(message = "sourceIds 不能为空")
    @Size(max = 500, message = "单次最多支持 500 条 sourceId")
    List<@NotBlank(message = "sourceId 不能为空") @Size(max = 128, message = "sourceId 长度不能超过 128") String> sourceIds
) {
}
