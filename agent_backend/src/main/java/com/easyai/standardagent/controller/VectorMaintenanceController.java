package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.VectorAliasSwitchRequest;
import com.easyai.standardagent.dto.VectorBuildRequest;
import com.easyai.standardagent.dto.VectorMetaBatchReindexRequest;
import com.easyai.standardagent.dto.VectorReindexSourceRequest;
import com.easyai.standardagent.service.VectorMaintenanceService;
import com.easyai.standardagent.vo.VectorAliasSwitchVo;
import com.easyai.standardagent.vo.VectorBuildStartVo;
import com.easyai.standardagent.vo.VectorBuildTaskVo;
import com.easyai.standardagent.vo.VectorIndexVersionVo;
import com.easyai.standardagent.vo.VectorMetaSourcePageVo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 向量数据维护接口。
 * 用于前端页面进行构建任务管理、索引版本管理与单条重建。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/vector")
public class VectorMaintenanceController {

    private final VectorMaintenanceService vectorMaintenanceService;

    /**
     * 启动向量构建任务（全量/增量）。
     */
    @PostMapping("/tasks/build")
    public ApiResponse<VectorBuildStartVo> startBuild(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody VectorBuildRequest request
    ) {
        return ApiResponses.success(vectorMaintenanceService.startBuild(authenticatedUser, request));
    }

    /**
     * 查询向量构建任务列表。
     */
    @GetMapping("/tasks")
    public ApiResponse<List<VectorBuildTaskVo>> listTasks(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "indexType", required = false) String indexType
    ) {
        return ApiResponses.success(vectorMaintenanceService.listTasks(authenticatedUser, indexType));
    }

    /**
     * 查询指定任务详情。
     */
    @GetMapping("/tasks/{taskNo}")
    public ApiResponse<VectorBuildTaskVo> taskDetail(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("taskNo") String taskNo
    ) {
        return ApiResponses.success(vectorMaintenanceService.getTask(authenticatedUser, taskNo));
    }

    /**
     * 查询索引版本列表。
     */
    @GetMapping("/index-versions")
    public ApiResponse<List<VectorIndexVersionVo>> listIndexVersions(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "indexType", required = false) String indexType
    ) {
        return ApiResponses.success(vectorMaintenanceService.listIndexVersions(authenticatedUser, indexType));
    }

    /**
     * 切换索引别名。
     */
    @PostMapping("/index-versions/switch-alias")
    public ApiResponse<VectorAliasSwitchVo> switchAlias(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody VectorAliasSwitchRequest request
    ) {
        return ApiResponses.success(vectorMaintenanceService.switchAlias(authenticatedUser, request));
    }

    /**
     * 手工重建指定来源数据向量。
     */
    @PostMapping("/reindex-source")
    public ApiResponse<Void> reindexSource(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody VectorReindexSourceRequest request
    ) {
        vectorMaintenanceService.reindexSource(authenticatedUser, request);
        return ApiResponses.success();
    }

    /**
     * 查询元数据列表（用于前端勾选后批量构建）。
     */
    @GetMapping("/meta/sources")
    public ApiResponse<VectorMetaSourcePageVo> listMetaSources(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "pageNo", defaultValue = "1") @Min(value = 1, message = "pageNo 最小为 1") Integer pageNo,
        @RequestParam(value = "pageSize", defaultValue = "20") @Min(value = 1, message = "pageSize 最小为 1")
        @Max(value = 100, message = "pageSize 最大为 100") Integer pageSize,
        @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ApiResponses.success(vectorMaintenanceService.listMetaSources(authenticatedUser, pageNo, pageSize, keyword));
    }

    /**
     * 按勾选 sourceId 批量重建元数据向量。
     */
    @PostMapping("/meta/reindex-batch")
    public ApiResponse<VectorBuildStartVo> reindexMetaBatch(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody VectorMetaBatchReindexRequest request
    ) {
        return ApiResponses.success(vectorMaintenanceService.reindexMetaBatch(authenticatedUser, request));
    }
}
