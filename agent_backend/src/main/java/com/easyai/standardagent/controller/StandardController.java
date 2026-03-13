package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.dto.StandardDiffRequest;
import com.easyai.standardagent.dto.StandardDraftRequest;
import com.easyai.standardagent.service.StandardService;
import com.easyai.standardagent.vo.StandardDiffVo;
import com.easyai.standardagent.vo.StandardDraftVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标准差异分析与草案生成接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/standards")
public class StandardController {

    private final StandardService standardService;

    /**
     * 比对两份标准文本并返回差异说明。
     */
    @PostMapping("/diff")
    public ApiResponse<StandardDiffVo> diff(@Valid @RequestBody StandardDiffRequest request) {
        return ApiResponses.success(standardService.diff(request));
    }

    /**
     * 生成标准草案内容。
     */
    @PostMapping("/draft")
    public ApiResponse<StandardDraftVo> draft(@Valid @RequestBody StandardDraftRequest request) {
        return ApiResponses.success(standardService.draft(request));
    }
}
