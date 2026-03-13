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
 * 条款实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_clause")
public class Clause {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("standard_id")
    private String standardId;

    @TableField("clause_no")
    private String clauseNo;

    private String title;

    private String content;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;

    /**
     * 兼容已有测试与调用方，仅按基础字段构造条款对象。
     */
    public Clause(Long id, String title, String content) {
        this.id = id;
        this.title = title;
        this.content = content;
    }
}
