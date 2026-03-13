package com.easyai.standardagent.service;

import com.easyai.standardagent.dto.ClauseSearchRequest;
import com.easyai.standardagent.vo.ClauseVo;

import java.util.List;

/**
 * 条款问答业务服务。
 */
public interface ClauseService {

    /**
     * 按 ID 查询条款详情。
     */
    ClauseVo getById(Long id);

    /**
     * 根据问题关键词搜索条款。
     */
    List<ClauseVo> search(ClauseSearchRequest request);
}
