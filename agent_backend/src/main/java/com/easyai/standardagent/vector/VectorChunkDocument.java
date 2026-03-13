package com.easyai.standardagent.vector;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 向量索引文档模型。
 */
@Data
@Builder
public class VectorChunkDocument {

    /**
     * 文档ID（建议 sourceId + chunkIndex）。
     */
    private String docId;

    /**
     * 来源类型：META/CLAUSE。
     */
    private String sourceType;

    /**
     * 来源业务ID。
     */
    private String sourceId;

    /**
     * 分片序号。
     */
    private Integer chunkIndex;

    /**
     * 业务标题。
     */
    private String title;

    /**
     * 语义文本内容。
     */
    private String content;

    /**
     * 向量数组。
     */
    private float[] vector;

    /**
     * 源数据更新时间。
     */
    private LocalDateTime updatedAt;
}
