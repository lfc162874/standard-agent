package com.easyai.standardagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 向量索引版本实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_vector_index_version")
public class VectorIndexVersion {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("index_type")
    private String indexType;

    @TableField("index_name")
    private String indexName;

    @TableField("alias_name")
    private String aliasName;

    @TableField("version_no")
    private Integer versionNo;

    private String status;

    @TableField("is_current")
    private Integer isCurrent;

    @TableField("doc_count")
    private Long docCount;

    private String remark;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("switched_at")
    private LocalDateTime switchedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
