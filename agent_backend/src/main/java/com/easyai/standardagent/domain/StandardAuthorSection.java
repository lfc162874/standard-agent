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
 * 标准编写章节实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_author_section")
public class StandardAuthorSection {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("task_no")
    private String taskNo;

    @TableField("section_no")
    private String sectionNo;

    @TableField("section_title")
    private String sectionTitle;

    @TableField("agent_type")
    private String agentType;

    private String status;

    @TableField("sort_no")
    private Integer sortNo;

    @TableField("content_md")
    private String contentMd;

    @TableField("word_count")
    private Integer wordCount;

    @TableField("token_input")
    private Integer tokenInput;

    @TableField("token_output")
    private Integer tokenOutput;

    @TableField("retry_count")
    private Integer retryCount;

    @TableField("source_refs_json")
    private String sourceRefsJson;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
