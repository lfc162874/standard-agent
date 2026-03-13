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
 * 标准编写规则实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_author_rule")
public class StandardAuthorRule {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("rule_code")
    private String ruleCode;

    @TableField("section_key")
    private String sectionKey;

    @TableField("rule_name")
    private String ruleName;

    @TableField("rule_content")
    private String ruleContent;

    @TableField("rule_source")
    private String ruleSource;

    private Integer status;

    @TableField("version_no")
    private Integer versionNo;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
