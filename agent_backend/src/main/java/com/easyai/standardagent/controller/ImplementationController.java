package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.dto.ImplementationRequest;
import com.easyai.standardagent.service.ImplementationService;
import com.easyai.standardagent.vo.ImplementationVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 实施建议生成接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/implementation")
public class ImplementationController {

    private final ImplementationService implementationService;

    /**
     * 根据草案内容输出可执行的实施建议。
     */
    @PostMapping
    public ApiResponse<ImplementationVo> generate(@Valid @RequestBody ImplementationRequest request) {
        return ApiResponses.success(implementationService.generate(request));
    }
}
