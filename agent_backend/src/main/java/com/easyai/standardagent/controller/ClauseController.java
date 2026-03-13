package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.dto.ClauseSearchRequest;
import com.easyai.standardagent.service.ClauseService;
import com.easyai.standardagent.vo.ClauseVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 条款问答相关接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/clauses")
public class ClauseController {

    private final ClauseService clauseService;

    /**
     * 按 ID 查询单条条款。
     */
    @GetMapping("/{id}")
    public ApiResponse<ClauseVo> getById(@PathVariable Long id) {
        return ApiResponses.success(clauseService.getById(id));
    }

    /**
     * 根据问题关键词检索条款，用于问答场景的基础召回。
     */
    @PostMapping("/search")
    public ApiResponse<List<ClauseVo>> search(@Valid @RequestBody ClauseSearchRequest request) {
        return ApiResponses.success(clauseService.search(request));
    }
}
