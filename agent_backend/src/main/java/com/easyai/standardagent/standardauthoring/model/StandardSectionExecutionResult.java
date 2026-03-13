package com.easyai.standardagent.standardauthoring.model;

import com.easyai.standardagent.agent.query.AgentEvidence;

import java.util.List;

/**
 * 单章节执行结果。
 *
 * @param sectionNo 章节编号
 * @param sectionTitle 章节标题
 * @param agentType Agent 类型
 * @param contentMd 章节正文
 * @param evidences 证据列表
 */
public record StandardSectionExecutionResult(
    String sectionNo,
    String sectionTitle,
    String agentType,
    String contentMd,
    List<AgentEvidence> evidences
) {
}
