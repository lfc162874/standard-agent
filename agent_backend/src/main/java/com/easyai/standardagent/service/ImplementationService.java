package com.easyai.standardagent.service;

import com.easyai.standardagent.dto.ImplementationRequest;
import com.easyai.standardagent.vo.ImplementationVo;

/**
 * 实施建议业务服务。
 */
public interface ImplementationService {

    /**
     * 根据草案生成实施建议。
     */
    ImplementationVo generate(ImplementationRequest request);
}
