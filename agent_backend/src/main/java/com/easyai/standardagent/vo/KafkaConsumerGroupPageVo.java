package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Consumer Group 分页结果。
 *
 * @param pageNo 当前页
 * @param pageSize 每页条数
 * @param total 总条数
 * @param records 列表数据
 */
public record KafkaConsumerGroupPageVo(
    int pageNo,
    int pageSize,
    long total,
    List<KafkaConsumerGroupItemVo> records
) {
}
