package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.StandardAuthorTaskCreateRequest;
import com.easyai.standardagent.service.StandardAuthoringService;
import com.easyai.standardagent.vo.StandardAuthorCancelVo;
import com.easyai.standardagent.vo.StandardAuthorExportVo;
import com.easyai.standardagent.vo.StandardAuthorAgentTraceVo;
import com.easyai.standardagent.vo.StandardAuthorSectionDetailVo;
import com.easyai.standardagent.vo.StandardAuthorSectionItemVo;
import com.easyai.standardagent.vo.StandardAuthorTaskCreateVo;
import com.easyai.standardagent.vo.StandardAuthorTaskDetailVo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 标准编写任务接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/standard-authoring/tasks")
public class StandardAuthoringController {

    private final StandardAuthoringService standardAuthoringService;

    /**
     * 创建标准编写任务。
     */
    @PostMapping
    public ApiResponse<StandardAuthorTaskCreateVo> createTask(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody StandardAuthorTaskCreateRequest request
    ) {
        return ApiResponses.success(standardAuthoringService.createTask(authenticatedUser, request));
    }

    /**
     * 查询任务详情。
     */
    @GetMapping("/{taskNo}")
    public ApiResponse<StandardAuthorTaskDetailVo> getTask(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.getTask(authenticatedUser, taskNo));
    }

    /**
     * 查询章节列表。
     */
    @GetMapping("/{taskNo}/sections")
    public ApiResponse<List<StandardAuthorSectionItemVo>> listSections(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.listSections(authenticatedUser, taskNo));
    }

    /**
     * 查询章节详情。
     */
    @GetMapping("/{taskNo}/sections/{sectionNo}")
    public ApiResponse<StandardAuthorSectionDetailVo> getSectionDetail(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo,
        @PathVariable("sectionNo") @NotBlank(message = "sectionNo 不能为空") String sectionNo
    ) {
        return ApiResponses.success(standardAuthoringService.getSectionDetail(authenticatedUser, taskNo, sectionNo));
    }

    /**
     * 手动触发导出。
     */
    @PostMapping("/{taskNo}/export-word")
    public ApiResponse<StandardAuthorExportVo> triggerExport(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.triggerExport(authenticatedUser, taskNo));
    }

    /**
     * 查询导出结果。
     */
    @GetMapping("/{taskNo}/export")
    public ApiResponse<StandardAuthorExportVo> getExport(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.getExport(authenticatedUser, taskNo));
    }

    /**
     * 订阅任务进度SSE流。
     */
    @GetMapping(value = "/{taskNo}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamTask(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return standardAuthoringService.streamTask(authenticatedUser, taskNo);
    }

    /**
     * 查询任务智能体运行轨迹。
     */
    @GetMapping("/{taskNo}/agent-traces")
    public ApiResponse<List<StandardAuthorAgentTraceVo>> listAgentTraces(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.listAgentTraces(authenticatedUser, taskNo));
    }

    /**
     * 取消任务。
     */
    @PostMapping("/{taskNo}/cancel")
    public ApiResponse<StandardAuthorCancelVo> cancelTask(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") @NotBlank(message = "taskNo 不能为空") String taskNo
    ) {
        return ApiResponses.success(standardAuthoringService.cancelTask(authenticatedUser, taskNo));
    }
}
