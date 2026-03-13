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
 * 标准编写任务实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_author_task")
public class StandardAuthorTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("task_no")
    private String taskNo;

    @TableField("user_id")
    private Long userId;

    private String topic;

    private String industry;

    @TableField("standard_type")
    private String standardType;

    private String mode;

    @TableField("conversation_id")
    private Long conversationId;

    @TableField("file_ids_json")
    private String fileIdsJson;

    @TableField("auto_export_word")
    private Integer autoExportWord;

    @TableField("model_name")
    private String modelName;

    private String status;

    @TableField("current_node")
    private String currentNode;

    @TableField("progress_percent")
    private Integer progressPercent;

    @TableField("outline_json")
    private String outlineJson;

    @TableField("review_report_json")
    private String reviewReportJson;

    @TableField("composed_document_json")
    private String composedDocumentJson;

    @TableField("error_message")
    private String errorMessage;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("finished_at")
    private LocalDateTime finishedAt;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
