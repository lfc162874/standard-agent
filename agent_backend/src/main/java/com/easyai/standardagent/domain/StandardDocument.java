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
 * 标准文档实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_document")
public class StandardDocument {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("standard_code")
    private String standardCode;

    private String content;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
