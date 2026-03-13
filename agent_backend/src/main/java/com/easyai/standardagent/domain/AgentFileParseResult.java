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
 * 文件 OCR 解析结果实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("agent_file_parse_result")
public class AgentFileParseResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("file_id")
    private Long fileId;

    @TableField("parse_engine")
    private String parseEngine;

    @TableField("parse_json")
    private String parseJson;

    @TableField("md_content")
    private String mdContent;

    @TableField("page_count")
    private Integer pageCount;

    @TableField("parse_time")
    private LocalDateTime parseTime;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}

