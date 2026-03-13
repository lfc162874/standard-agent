package com.easyai.standardagent.vector;

import java.util.List;

/**
 * 向量构建任务消息。
 *
 * @param taskId 任务ID（t_vector_build_task.id）
 * @param taskType 任务类型：DEFAULT / SELECTIVE_META
 * @param sourceIds 选择性构建的来源ID列表，仅 SELECTIVE_META 使用
 */
public record VectorBuildTaskMessage(
    Long taskId,
    String taskType,
    List<String> sourceIds
) {
    public static final String TYPE_DEFAULT = "DEFAULT";
    public static final String TYPE_SELECTIVE_META = "SELECTIVE_META";
}
