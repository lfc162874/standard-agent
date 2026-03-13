package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.FileBatchDeleteRequest;
import com.easyai.standardagent.dto.FileRenameRequest;
import com.easyai.standardagent.service.FileParseService;
import com.easyai.standardagent.vo.FileBatchDeleteVo;
import com.easyai.standardagent.vo.FileContentPageVo;
import com.easyai.standardagent.vo.FileDeleteVo;
import com.easyai.standardagent.vo.FileInfoVo;
import com.easyai.standardagent.vo.FileMetadataVo;
import com.easyai.standardagent.vo.FilePageVo;
import com.easyai.standardagent.vo.FileUploadVo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件解析模块接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/file")
public class FileParseController {

    private final FileParseService fileParseService;

    /**
     * 上传文件（仅上传，不触发解析）。
     */
    @PostMapping("/upload")
    public ApiResponse<FileUploadVo> upload(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam("file") MultipartFile file
    ) {
        return ApiResponses.success(fileParseService.upload(authenticatedUser, file));
    }

    /**
     * 分页查询文件列表。
     */
    @GetMapping("/page")
    public ApiResponse<FilePageVo> page(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "pageNo", defaultValue = "1") @Min(value = 1, message = "pageNo 最小为 1") Integer pageNo,
        @RequestParam(value = "pageSize", defaultValue = "20") @Min(value = 1, message = "pageSize 最小为 1")
        @Max(value = 100, message = "pageSize 最大为 100") Integer pageSize,
        @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ApiResponses.success(fileParseService.page(authenticatedUser, pageNo, pageSize, keyword));
    }

    /**
     * 查询文件详情。
     */
    @GetMapping("/{fileId}")
    public ApiResponse<FileInfoVo> detail(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId
    ) {
        return ApiResponses.success(fileParseService.detail(authenticatedUser, fileId));
    }

    /**
     * 手动启动文件解析任务。
     */
    @PostMapping("/{fileId}/parse/start")
    public ApiResponse<FileUploadVo> startParse(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId
    ) {
        return ApiResponses.success(fileParseService.startParse(authenticatedUser, fileId));
    }

    /**
     * 重试文件解析。
     */
    @PostMapping("/{fileId}/parse/retry")
    public ApiResponse<FileUploadVo> retryParse(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId
    ) {
        return ApiResponses.success(fileParseService.retryParse(authenticatedUser, fileId));
    }

    /**
     * 文件重命名。
     */
    @PutMapping("/{fileId}/name")
    public ApiResponse<FileInfoVo> rename(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId,
        @Valid @RequestBody FileRenameRequest request
    ) {
        return ApiResponses.success(fileParseService.rename(authenticatedUser, fileId, request.fileName()));
    }

    /**
     * 删除文件（逻辑删除）。
     */
    @DeleteMapping("/{fileId}")
    public ApiResponse<FileDeleteVo> delete(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId
    ) {
        return ApiResponses.success(fileParseService.delete(authenticatedUser, fileId));
    }

    /**
     * 批量删除文件（逻辑删除）。
     */
    @PostMapping("/batch-delete")
    public ApiResponse<FileBatchDeleteVo> batchDelete(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody FileBatchDeleteRequest request
    ) {
        return ApiResponses.success(fileParseService.batchDelete(authenticatedUser, request.fileIds()));
    }

    /**
     * 分页查询文件解析出的结构化元数据。
     */
    @GetMapping("/{fileId}/contents")
    public ApiResponse<FileContentPageVo> contentPage(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId,
        @RequestParam(value = "pageNo", defaultValue = "1") @Min(value = 1, message = "pageNo 最小为 1") Integer pageNo,
        @RequestParam(value = "pageSize", defaultValue = "20") @Min(value = 1, message = "pageSize 最小为 1")
        @Max(value = 100, message = "pageSize 最大为 100") Integer pageSize,
        @RequestParam(value = "contentType", required = false) String contentType
    ) {
        return ApiResponses.success(fileParseService.contentPage(authenticatedUser, fileId, pageNo, pageSize, contentType));
    }

    /**
     * 查询文件解析元数据详情。
     */
    @GetMapping("/{fileId}/metadata")
    public ApiResponse<FileMetadataVo> metadata(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("fileId") Long fileId
    ) {
        return ApiResponses.success(fileParseService.metadata(authenticatedUser, fileId));
    }
}
