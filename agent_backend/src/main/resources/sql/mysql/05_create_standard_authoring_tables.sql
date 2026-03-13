-- 标准编写模块建表脚本（MySQL 8+）
-- 数据库名：db_standard_agent
-- 规范：
-- 1) 主键统一 id BIGINT UNSIGNED AUTO_INCREMENT
-- 2) 统一审计字段 created_at / updated_at / is_deleted
-- 3) 字段命名统一 snake_case
-- 4) 状态字段采用可读字符串枚举，便于排障

USE `db_standard_agent`;

CREATE TABLE IF NOT EXISTS `t_standard_author_rule` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `rule_code` VARCHAR(64) NOT NULL COMMENT '规则编码',
    `section_key` VARCHAR(64) NOT NULL COMMENT '章节标识，如SCOPE/TERMS/TECH_REQ',
    `rule_name` VARCHAR(128) NOT NULL COMMENT '规则名称',
    `rule_content` TEXT NOT NULL COMMENT '规则内容',
    `rule_source` VARCHAR(128) NOT NULL DEFAULT 'GB/T 1.1-2020' COMMENT '规则来源',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态:1启用,0禁用',
    `version_no` INT NOT NULL DEFAULT 1 COMMENT '规则版本',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_standard_author_rule_code` (`rule_code`),
    KEY `idx_t_standard_author_rule_section` (`section_key`),
    KEY `idx_t_standard_author_rule_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写规则表';

CREATE TABLE IF NOT EXISTS `t_standard_author_template` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `template_code` VARCHAR(64) NOT NULL COMMENT '模板编码',
    `template_name` VARCHAR(128) NOT NULL COMMENT '模板名称',
    `section_key` VARCHAR(64) NOT NULL COMMENT '章节标识',
    `template_content` LONGTEXT NOT NULL COMMENT '模板内容（Prompt模板）',
    `model_name` VARCHAR(64) NULL COMMENT '默认模型名称',
    `temperature` DECIMAL(4,2) NOT NULL DEFAULT 0.30 COMMENT '采样温度',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态:1启用,0禁用',
    `version_no` INT NOT NULL DEFAULT 1 COMMENT '模板版本',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_standard_author_template_code` (`template_code`),
    KEY `idx_t_standard_author_template_section` (`section_key`),
    KEY `idx_t_standard_author_template_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写模板表';

CREATE TABLE IF NOT EXISTS `t_standard_author_task` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务号',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '创建用户ID',
    `topic` VARCHAR(255) NOT NULL COMMENT '标准主题',
    `industry` VARCHAR(128) NOT NULL COMMENT '行业',
    `standard_type` VARCHAR(64) NOT NULL COMMENT '标准类型',
    `mode` VARCHAR(32) NOT NULL DEFAULT 'AUTO' COMMENT '运行模式:AUTO/MANUAL',
    `conversation_id` BIGINT UNSIGNED NULL COMMENT '关联会话ID',
    `file_ids_json` VARCHAR(2000) NULL COMMENT '参与编写的文件ID列表JSON',
    `auto_export_word` TINYINT NOT NULL DEFAULT 1 COMMENT '是否自动导出Word:1是,0否',
    `model_name` VARCHAR(64) NULL COMMENT '执行模型名称',
    `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态',
    `current_node` VARCHAR(64) NULL COMMENT '当前节点',
    `progress_percent` INT NOT NULL DEFAULT 0 COMMENT '任务进度0-100',
    `outline_json` LONGTEXT NULL COMMENT '规划目录JSON',
    `review_report_json` LONGTEXT NULL COMMENT '校对报告JSON',
    `composed_document_json` LONGTEXT NULL COMMENT '编排后的完整文稿JSON',
    `error_message` VARCHAR(1000) NULL COMMENT '错误信息',
    `started_at` DATETIME NULL COMMENT '开始时间',
    `finished_at` DATETIME NULL COMMENT '完成时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_standard_author_task_no` (`task_no`),
    KEY `idx_t_standard_author_task_user` (`user_id`),
    KEY `idx_t_standard_author_task_status` (`status`),
    KEY `idx_t_standard_author_task_created` (`created_at`),
    CONSTRAINT `fk_t_standard_author_task_user_id` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写任务表';

CREATE TABLE IF NOT EXISTS `t_standard_author_section` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务号',
    `section_no` VARCHAR(32) NOT NULL COMMENT '章节编号',
    `section_title` VARCHAR(255) NOT NULL COMMENT '章节标题',
    `agent_type` VARCHAR(64) NOT NULL COMMENT 'Agent类型',
    `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '章节状态',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序序号',
    `content_md` LONGTEXT NULL COMMENT '章节正文Markdown',
    `word_count` INT NOT NULL DEFAULT 0 COMMENT '字数',
    `token_input` INT NOT NULL DEFAULT 0 COMMENT '输入token数',
    `token_output` INT NOT NULL DEFAULT 0 COMMENT '输出token数',
    `retry_count` INT NOT NULL DEFAULT 0 COMMENT '重试次数',
    `source_refs_json` LONGTEXT NULL COMMENT '章节证据摘要JSON',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_standard_author_section_task_sec` (`task_no`, `section_no`),
    KEY `idx_t_standard_author_section_task` (`task_no`),
    KEY `idx_t_standard_author_section_status` (`status`),
    KEY `idx_t_standard_author_section_sort` (`task_no`, `sort_no`),
    CONSTRAINT `fk_t_standard_author_section_task_no` FOREIGN KEY (`task_no`) REFERENCES `t_standard_author_task` (`task_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写章节结果表';

CREATE TABLE IF NOT EXISTS `t_standard_author_reference` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务号',
    `section_no` VARCHAR(32) NOT NULL COMMENT '章节编号',
    `ref_type` VARCHAR(32) NOT NULL COMMENT '引用类型:RULE/INDUSTRY/FILE',
    `ref_source` VARCHAR(128) NULL COMMENT '引用来源',
    `ref_id` VARCHAR(128) NULL COMMENT '来源ID',
    `ref_name` VARCHAR(255) NULL COMMENT '引用名称',
    `ref_uri` VARCHAR(1000) NULL COMMENT '引用地址',
    `quote_text` TEXT NULL COMMENT '引用文本',
    `score` DECIMAL(7,4) NULL COMMENT '匹配得分',
    `page_no` INT NULL COMMENT '页码',
    `chunk_id` VARCHAR(128) NULL COMMENT '分块ID',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_t_standard_author_reference_task_sec` (`task_no`, `section_no`),
    KEY `idx_t_standard_author_reference_type` (`ref_type`),
    KEY `idx_t_standard_author_reference_score` (`score`),
    CONSTRAINT `fk_t_standard_author_reference_task_no` FOREIGN KEY (`task_no`) REFERENCES `t_standard_author_task` (`task_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写引用证据表';

CREATE TABLE IF NOT EXISTS `t_standard_author_export` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务号',
    `file_name` VARCHAR(255) NOT NULL COMMENT '导出文件名',
    `file_type` VARCHAR(32) NOT NULL DEFAULT 'docx' COMMENT '文件类型',
    `oss_url` VARCHAR(1000) NULL COMMENT 'OSS地址',
    `file_size` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '导出状态',
    `error_message` VARCHAR(1000) NULL COMMENT '导出错误信息',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_standard_author_export_task_no` (`task_no`),
    KEY `idx_t_standard_author_export_status` (`status`),
    CONSTRAINT `fk_t_standard_author_export_task_no` FOREIGN KEY (`task_no`) REFERENCES `t_standard_author_task` (`task_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准编写导出记录表';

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
