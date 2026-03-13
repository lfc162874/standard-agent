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
 * 向量构建任务实体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_vector_build_task")
public class VectorBuildTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("task_no")
    private String taskNo;

    @TableField("index_type")
    private String indexType;

    @TableField("build_mode")
    private String buildMode;

    @TableField("target_index_name")
    private String targetIndexName;

    private String status;

    @TableField("total_count")
    private Long totalCount;

    @TableField("success_count")
    private Long successCount;

    @TableField("fail_count")
    private Long failCount;

    @TableField("progress_percent")
    private Integer progressPercent;

    @TableField("cursor_update_time")
    private LocalDateTime cursorUpdateTime;

    @TableField("auto_switch_alias")
    private Integer autoSwitchAlias;

    @TableField("operator_user_id")
    private Long operatorUserId;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("finished_at")
    private LocalDateTime finishedAt;

    @TableField("last_error")
    private String lastError;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
