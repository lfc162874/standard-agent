package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.VectorAliasSwitchRequest;
import com.easyai.standardagent.dto.VectorBuildRequest;
import com.easyai.standardagent.dto.VectorMetaBatchReindexRequest;
import com.easyai.standardagent.dto.VectorReindexSourceRequest;
import com.easyai.standardagent.vo.VectorAliasSwitchVo;
import com.easyai.standardagent.vo.VectorBuildStartVo;
import com.easyai.standardagent.vo.VectorBuildTaskVo;
import com.easyai.standardagent.vo.VectorIndexVersionVo;
import com.easyai.standardagent.vo.VectorMetaSourcePageVo;

import java.util.List;

/**
 * 向量数据维护服务。
 */
public interface VectorMaintenanceService {

    /**
     * 启动向量构建任务。
     */
    VectorBuildStartVo startBuild(AuthenticatedUser authenticatedUser, VectorBuildRequest request);

    /**
     * 查询构建任务列表。
     */
    List<VectorBuildTaskVo> listTasks(AuthenticatedUser authenticatedUser, String indexType);

    /**
     * 查询构建任务详情。
     */
    VectorBuildTaskVo getTask(AuthenticatedUser authenticatedUser, String taskNo);

    /**
     * 查询索引版本列表。
     */
    List<VectorIndexVersionVo> listIndexVersions(AuthenticatedUser authenticatedUser, String indexType);

    /**
     * 切换索引别名。
     */
    VectorAliasSwitchVo switchAlias(AuthenticatedUser authenticatedUser, VectorAliasSwitchRequest request);

    /**
     * 手工重建指定来源数据向量。
     */
    void reindexSource(AuthenticatedUser authenticatedUser, VectorReindexSourceRequest request);

    /**
     * 查询可勾选的元数据来源分页列表。
     */
    VectorMetaSourcePageVo listMetaSources(AuthenticatedUser authenticatedUser, Integer pageNo, Integer pageSize, String keyword);

    /**
     * 按 sourceId 列表异步批量重建元数据向量。
     */
    VectorBuildStartVo reindexMetaBatch(AuthenticatedUser authenticatedUser, VectorMetaBatchReindexRequest request);
}
