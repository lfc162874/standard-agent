-- 标准编写模块智能体轨迹表脚本（MySQL 8+）
-- 作用：记录每个 Agent 的运行过程，支持前端实时展示“执行轨迹”。

USE `db_standard_agent`;

CREATE TABLE IF NOT EXISTS `t_standard_author_agent_trace` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务号',
    `agent_key` VARCHAR(128) NOT NULL COMMENT '智能体键（如 plan_agent / section_agent_4）',
    `agent_name` VARCHAR(128) NOT NULL COMMENT '智能体名称（如 PlanAgent）',
    `agent_type` VARCHAR(64) NOT NULL COMMENT '智能体类型（GRAPH_NODE/SECTION_AGENT/EXPORT）',
    `section_no` VARCHAR(32) NULL COMMENT '章节编号（章节智能体时有值）',
    `section_title` VARCHAR(255) NULL COMMENT '章节标题（章节智能体时有值）',
    `status` VARCHAR(32) NOT NULL DEFAULT 'RUNNING' COMMENT '状态：RUNNING/SUCCESS/FAILED',
    `input_summary` VARCHAR(2000) NULL COMMENT '输入摘要',
    `output_summary` VARCHAR(2000) NULL COMMENT '输出摘要',
    `thinking_json` LONGTEXT NULL COMMENT '思考过程JSON（结构化轨迹）',
    `error_message` VARCHAR(1000) NULL COMMENT '错误信息',
    `started_at` DATETIME NULL COMMENT '开始时间',
    `finished_at` DATETIME NULL COMMENT '结束时间',
    `duration_ms` BIGINT NULL COMMENT '耗时毫秒',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_t_standard_author_agent_trace_task` (`task_no`),
    KEY `idx_t_standard_author_agent_trace_task_id` (`task_no`, `id`),
    KEY `idx_t_standard_author_agent_trace_status` (`status`),
    KEY `idx_t_standard_author_agent_trace_agent` (`agent_key`),
    CONSTRAINT `fk_t_standard_author_agent_trace_task_no` FOREIGN KEY (`task_no`) REFERENCES `t_standard_author_task` (`task_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写智能体运行轨迹表';
