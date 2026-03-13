package com.easyai.standardagent.vo;

import java.math.BigDecimal;

/**
 * 标准编写引用证据项。
 *
 * @param refType 引用类型
 * @param refSource 引用来源
 * @param refId 来源ID
 * @param refName 引用名称
 * @param refUri 引用地址
 * @param quoteText 引用文本
 * @param score 匹配得分
 * @param pageNo 页码
 * @param chunkId 分块ID
 */
public record StandardAuthorReferenceItemVo(
    String refType,
    String refSource,
    String refId,
    String refName,
    String refUri,
    String quoteText,
    BigDecimal score,
    Integer pageNo,
    String chunkId
) {
}
