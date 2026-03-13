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
 * 文件上传记录实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("agent_file")
public class AgentFile {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("file_name")
    private String fileName;

    @TableField("file_type")
    private String fileType;

    @TableField("oss_url")
    private String ossUrl;

    @TableField("file_size")
    private Long fileSize;

    @TableField("upload_user_id")
    private Long uploadUserId;

    @TableField("upload_user")
    private String uploadUser;

    @TableField("upload_time")
    private LocalDateTime uploadTime;

    @TableField("parse_status")
    private Integer parseStatus;

    @TableField("parse_task_no")
    private String parseTaskNo;

    @TableField("parse_error")
    private String parseError;

    @TableField("parsed_at")
    private LocalDateTime parsedAt;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}

