package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 服务健康检查接口。
 */
@RestController
@RequestMapping(ApiPathConstants.API_PREFIX + "/health")
public class HealthController {

    /**
     * 返回应用基础健康状态。
     */
    @GetMapping
    public ApiResponse<Map<String, String>> health() {
        return ApiResponses.success(Map.of("status", "UP"));
    }
}
