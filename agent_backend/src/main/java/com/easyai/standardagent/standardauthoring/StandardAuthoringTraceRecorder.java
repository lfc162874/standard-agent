package com.easyai.standardagent.standardauthoring;

import com.easyai.standardagent.domain.StandardAuthorAgentTrace;
import com.easyai.standardagent.repository.StandardAuthorAgentTraceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 标准编写智能体轨迹记录器。
 *
 * <p>职责：
 * 1) 在 Agent 开始时写入 RUNNING 轨迹；
 * 2) 在 Agent 成功/失败时回写结束时间与耗时；
 * 3) 统一做文本裁剪，防止轨迹字段过长写库失败。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StandardAuthoringTraceRecorder {

    private static final int SUMMARY_MAX_LEN = 2000;
    private static final int ERROR_MAX_LEN = 1000;
    private static final int THINKING_MAX_LEN = 8000;

    private final StandardAuthorAgentTraceRepository traceRepository;
    private final ObjectMapper objectMapper;

    /**
     * 记录 Agent 开始执行。
     */
    public StandardAuthorAgentTrace start(String taskNo,
                                          String agentKey,
                                          String agentName,
                                          String agentType,
                                          String sectionNo,
                                          String sectionTitle,
                                          String inputSummary) {
        return start(taskNo, agentKey, agentName, agentType, sectionNo, sectionTitle, inputSummary, null);
    }

    /**
     * 记录 Agent 开始执行（含思考过程快照）。
     */
    public StandardAuthorAgentTrace start(String taskNo,
                                          String agentKey,
                                          String agentName,
                                          String agentType,
                                          String sectionNo,
                                          String sectionTitle,
                                          String inputSummary,
                                          Object thinkingSnapshot) {
        LocalDateTime now = LocalDateTime.now();
        StandardAuthorAgentTrace trace = new StandardAuthorAgentTrace();
        trace.setTaskNo(taskNo);
        trace.setAgentKey(limitText(agentKey, 128));
        trace.setAgentName(limitText(agentName, 128));
        trace.setAgentType(limitText(agentType, 64));
        trace.setSectionNo(limitText(sectionNo, 32));
        trace.setSectionTitle(limitText(sectionTitle, 255));
        trace.setStatus("RUNNING");
        trace.setInputSummary(limitText(inputSummary, SUMMARY_MAX_LEN));
        trace.setOutputSummary(null);
        trace.setThinkingJson(toThinkingJson(thinkingSnapshot));
        trace.setErrorMessage(null);
        trace.setStartedAt(now);
        trace.setFinishedAt(null);
        trace.setDurationMs(null);
        trace.setCreatedAt(now);
        trace.setUpdatedAt(now);
        trace.setIsDeleted(0);
        traceRepository.insert(trace);
        return trace;
    }

    /**
     * 记录 Agent 成功结束。
     */
    public void success(StandardAuthorAgentTrace trace, String outputSummary) {
        success(trace, outputSummary, null);
    }

    /**
     * 记录 Agent 成功结束（含思考过程快照）。
     */
    public void success(StandardAuthorAgentTrace trace, String outputSummary, Object thinkingSnapshot) {
        if (trace == null || trace.getId() == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        trace.setStatus("SUCCESS");
        trace.setOutputSummary(limitText(outputSummary, SUMMARY_MAX_LEN));
        if (thinkingSnapshot != null) {
            trace.setThinkingJson(toThinkingJson(thinkingSnapshot));
        }
        trace.setErrorMessage(null);
        trace.setFinishedAt(now);
        trace.setDurationMs(calcDurationMs(trace.getStartedAt(), now));
        trace.setUpdatedAt(now);
        traceRepository.updateById(trace);
    }

    /**
     * 记录 Agent 失败结束。
     */
    public void fail(StandardAuthorAgentTrace trace, String errorMessage) {
        fail(trace, errorMessage, null);
    }

    /**
     * 记录 Agent 失败结束（含思考过程快照）。
     */
    public void fail(StandardAuthorAgentTrace trace, String errorMessage, Object thinkingSnapshot) {
        if (trace == null || trace.getId() == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        trace.setStatus("FAILED");
        if (thinkingSnapshot != null) {
            trace.setThinkingJson(toThinkingJson(thinkingSnapshot));
        }
        trace.setErrorMessage(limitText(errorMessage, ERROR_MAX_LEN));
        trace.setFinishedAt(now);
        trace.setDurationMs(calcDurationMs(trace.getStartedAt(), now));
        trace.setUpdatedAt(now);
        traceRepository.updateById(trace);
    }

    private Long calcDurationMs(LocalDateTime startedAt, LocalDateTime finishedAt) {
        if (startedAt == null || finishedAt == null) {
            return null;
        }
        long duration = Duration.between(startedAt, finishedAt).toMillis();
        return Math.max(duration, 0L);
    }

    private String limitText(String text, int maxLen) {
        if (!StringUtils.hasText(text)) {
            return text;
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        log.debug("标准编写轨迹文本过长，已截断。maxLen={}", maxLen);
        return trimmed.substring(0, maxLen);
    }

    private String toThinkingJson(Object thinkingSnapshot) {
        if (thinkingSnapshot == null) {
            return null;
        }
        if (thinkingSnapshot instanceof String text) {
            return limitText(text, THINKING_MAX_LEN);
        }
        try {
            return limitText(objectMapper.writeValueAsString(thinkingSnapshot), THINKING_MAX_LEN);
        } catch (Exception ex) {
            log.warn("思考过程快照序列化失败，已忽略。reason={}", ex.getMessage());
            return null;
        }
    }
}
