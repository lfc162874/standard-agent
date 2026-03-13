package com.easyai.standardagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 标准编写引用证据实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_author_reference")
public class StandardAuthorReference {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("task_no")
    private String taskNo;

    @TableField("section_no")
    private String sectionNo;

    @TableField("ref_type")
    private String refType;

    @TableField("ref_source")
    private String refSource;

    @TableField("ref_id")
    private String refId;

    @TableField("ref_name")
    private String refName;

    @TableField("ref_uri")
    private String refUri;

    @TableField("quote_text")
    private String quoteText;

    private BigDecimal score;

    @TableField("page_no")
    private Integer pageNo;

    @TableField("chunk_id")
    private String chunkId;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
