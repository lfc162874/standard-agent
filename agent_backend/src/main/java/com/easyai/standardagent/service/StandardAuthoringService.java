package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.StandardAuthorTaskCreateRequest;
import com.easyai.standardagent.vo.StandardAuthorCancelVo;
import com.easyai.standardagent.vo.StandardAuthorExportVo;
import com.easyai.standardagent.vo.StandardAuthorAgentTraceVo;
import com.easyai.standardagent.vo.StandardAuthorSectionDetailVo;
import com.easyai.standardagent.vo.StandardAuthorSectionItemVo;
import com.easyai.standardagent.vo.StandardAuthorTaskCreateVo;
import com.easyai.standardagent.vo.StandardAuthorTaskDetailVo;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 标准编写业务服务。
 */
public interface StandardAuthoringService {

    /**
     * 创建标准编写任务并异步投递执行。
     */
    StandardAuthorTaskCreateVo createTask(AuthenticatedUser authenticatedUser, StandardAuthorTaskCreateRequest request);

    /**
     * 查询任务详情。
     */
    StandardAuthorTaskDetailVo getTask(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 查询章节列表。
     */
    List<StandardAuthorSectionItemVo> listSections(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 查询章节详情。
     */
    StandardAuthorSectionDetailVo getSectionDetail(AuthenticatedUser authenticatedUser, String taskNo, String sectionNo);

    /**
     * 手动触发导出。
     */
    StandardAuthorExportVo triggerExport(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 查询导出结果。
     */
    StandardAuthorExportVo getExport(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 取消任务。
     */
    StandardAuthorCancelVo cancelTask(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 订阅任务进度流。
     */
    SseEmitter streamTask(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 查询任务智能体运行轨迹。
     */
    List<StandardAuthorAgentTraceVo> listAgentTraces(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 消费任务消息。
     */
    void consumeTaskMessage(String payload);
}
