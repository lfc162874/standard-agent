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
 * 标准编写智能体运行轨迹实体。
 *
 * <p>用于记录每个 Agent 的开始、结束、耗时和摘要，供前端实时展示“运行过程”。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_standard_author_agent_trace")
public class StandardAuthorAgentTrace {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("task_no")
    private String taskNo;

    @TableField("agent_key")
    private String agentKey;

    @TableField("agent_name")
    private String agentName;

    @TableField("agent_type")
    private String agentType;

    @TableField("section_no")
    private String sectionNo;

    @TableField("section_title")
    private String sectionTitle;

    private String status;

    @TableField("input_summary")
    private String inputSummary;

    @TableField("output_summary")
    private String outputSummary;

    @TableField("thinking_json")
    private String thinkingJson;

    @TableField("error_message")
    private String errorMessage;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("finished_at")
    private LocalDateTime finishedAt;

    @TableField("duration_ms")
    private Long durationMs;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
