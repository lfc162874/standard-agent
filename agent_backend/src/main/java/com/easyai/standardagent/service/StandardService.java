package com.easyai.standardagent.service;

import com.easyai.standardagent.dto.StandardDiffRequest;
import com.easyai.standardagent.dto.StandardDraftRequest;
import com.easyai.standardagent.vo.StandardDiffVo;
import com.easyai.standardagent.vo.StandardDraftVo;

/**
 * 标准分析与生成业务服务。
 */
public interface StandardService {

    /**
     * 两份标准差异比对。
     */
    StandardDiffVo diff(StandardDiffRequest request);

    /**
     * 生成标准草案。
     */
    StandardDraftVo draft(StandardDraftRequest request);
}
