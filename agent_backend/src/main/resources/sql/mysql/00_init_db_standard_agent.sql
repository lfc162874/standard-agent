-- 一体化初始化脚本（MySQL 8+）
-- 用途：一次执行完成建库 + 建表
-- 数据库名：db_standard_agent

CREATE DATABASE IF NOT EXISTS `db_standard_agent`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;

USE `db_standard_agent`;

-- 表规范：
-- 1) 业务表统一 t_ 前缀
-- 2) 字段名统一 snake_case
-- 3) 主键统一 id BIGINT UNSIGNED AUTO_INCREMENT
-- 4) 统一审计字段 created_at / updated_at / is_deleted

CREATE TABLE IF NOT EXISTS `t_user` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `username` VARCHAR(64) NOT NULL COMMENT '登录用户名',
    `password` VARCHAR(100) NOT NULL COMMENT 'BCrypt加密密码',
    `nickname` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '昵称',
    `role_code` VARCHAR(32) NOT NULL DEFAULT 'USER' COMMENT '角色编码',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态:1启用,0禁用',
    `last_login_at` DATETIME NULL COMMENT '最后登录时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_user_username` (`username`),
    KEY `idx_t_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统用户表';

CREATE TABLE IF NOT EXISTS `t_refresh_token` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
    `token_hash` CHAR(64) NOT NULL COMMENT 'refresh token 的 SHA-256 摘要',
    `expires_at` DATETIME NOT NULL COMMENT '过期时间',
    `revoked_at` DATETIME NULL COMMENT '撤销时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_refresh_token_hash` (`token_hash`),
    KEY `idx_t_refresh_token_user_id` (`user_id`),
    KEY `idx_t_refresh_token_expires_at` (`expires_at`),
    CONSTRAINT `fk_t_refresh_token_user_id` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='刷新令牌表';

CREATE TABLE IF NOT EXISTS `t_clause` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `standard_id` VARCHAR(64) NULL COMMENT '标准唯一标识',
    `clause_no` VARCHAR(64) NULL COMMENT '条款编号',
    `title` VARCHAR(256) NOT NULL COMMENT '条款标题',
    `content` VARCHAR(2000) NOT NULL COMMENT '条款内容',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_t_clause_standard_id` (`standard_id`),
    KEY `idx_t_clause_clause_no` (`clause_no`),
    KEY `idx_t_clause_title` (`title`(64))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='条款表';

CREATE TABLE IF NOT EXISTS `t_standard_document` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `standard_code` VARCHAR(128) NOT NULL COMMENT '标准编号',
    `content` VARCHAR(2000) NOT NULL COMMENT '标准内容',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_t_standard_document_code` (`standard_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准文档表';

CREATE TABLE IF NOT EXISTS `drms_standard_middle_sync` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `a001` VARCHAR(64) NOT NULL COMMENT '标准唯一标识',
    `a100` VARCHAR(128) NULL COMMENT '标准号',
    `a100sim` VARCHAR(128) NULL COMMENT '标准号简写',
    `a298` VARCHAR(500) NULL COMMENT '标准名称',
    `a301` VARCHAR(500) NULL COMMENT '原文题名',
    `a302` VARCHAR(500) NULL COMMENT '英文题名',
    `a104cn` VARCHAR(255) NULL COMMENT '发布单位中文名称',
    `a101` VARCHAR(64) NULL COMMENT '发布日期',
    `a205` VARCHAR(64) NULL COMMENT '实施日期',
    `a200` VARCHAR(128) NULL COMMENT '标准状态',
    `a203` VARCHAR(128) NULL COMMENT '有效区域',
    `a330` TEXT NULL COMMENT '文摘适用范围',
    `a461` VARCHAR(255) NULL COMMENT '代替标准',
    `a462` VARCHAR(255) NULL COMMENT '被代替标准',
    `a502` VARCHAR(500) NULL COMMENT '引用标准',
    `a800` VARCHAR(255) NULL COMMENT '采标情况',
    `a825cn` VARCHAR(255) NULL COMMENT '中国标准分类号',
    `a826cn` VARCHAR(255) NULL COMMENT '国际标准分类号',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_drms_standard_middle_sync_a001` (`a001`),
    KEY `idx_drms_standard_middle_sync_update_time` (`update_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标准元数据同步表';

CREATE TABLE IF NOT EXISTS `conversation` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话ID',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
    `title` VARCHAR(128) NOT NULL COMMENT '会话标题',
    `model_name` VARCHAR(64) NOT NULL COMMENT '模型名称',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_user_id` (`user_id`),
    KEY `idx_conversation_update_time` (`update_time`),
    CONSTRAINT `fk_conversation_user_id` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会话表';

CREATE TABLE IF NOT EXISTS `conversation_message` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    `conversation_id` BIGINT UNSIGNED NOT NULL COMMENT '会话ID',
    `role` VARCHAR(16) NOT NULL COMMENT '角色:user/assistant/system',
    `content` TEXT NOT NULL COMMENT '消息内容',
    `token_count` INT NOT NULL DEFAULT 0 COMMENT 'Token 数',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_message_conversation_id` (`conversation_id`),
    KEY `idx_conversation_message_create_time` (`create_time`),
    CONSTRAINT `fk_conversation_message_conversation_id`
        FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会话消息表';

CREATE TABLE IF NOT EXISTS `t_vector_index_version` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `index_type` VARCHAR(32) NOT NULL COMMENT '索引类型：META/CLAUSE',
    `index_name` VARCHAR(128) NOT NULL COMMENT '索引名称',
    `alias_name` VARCHAR(128) NOT NULL COMMENT '别名名称',
    `version_no` INT NOT NULL COMMENT '版本号',
    `status` VARCHAR(32) NOT NULL COMMENT '状态：BUILDING/READY/FAILED',
    `is_current` TINYINT NOT NULL DEFAULT 0 COMMENT '是否当前生效版本:0否,1是',
    `doc_count` BIGINT NOT NULL DEFAULT 0 COMMENT '文档数量',
    `remark` VARCHAR(500) NULL COMMENT '备注',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `switched_at` DATETIME NULL COMMENT '别名切换时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_vector_index_version_name` (`index_name`),
    KEY `idx_t_vector_index_version_type` (`index_type`),
    KEY `idx_t_vector_index_version_current` (`index_type`, `is_current`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='向量索引版本表';

CREATE TABLE IF NOT EXISTS `t_vector_build_task` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_no` VARCHAR(64) NOT NULL COMMENT '任务编号',
    `index_type` VARCHAR(32) NOT NULL COMMENT '索引类型：META/CLAUSE',
    `build_mode` VARCHAR(32) NOT NULL COMMENT '构建模式：FULL/INCREMENTAL',
    `target_index_name` VARCHAR(128) NOT NULL COMMENT '目标索引名称',
    `status` VARCHAR(32) NOT NULL COMMENT '任务状态：PENDING/RUNNING/SUCCESS/FAILED',
    `total_count` BIGINT NOT NULL DEFAULT 0 COMMENT '总处理数量',
    `success_count` BIGINT NOT NULL DEFAULT 0 COMMENT '成功数量',
    `fail_count` BIGINT NOT NULL DEFAULT 0 COMMENT '失败数量',
    `progress_percent` INT NOT NULL DEFAULT 0 COMMENT '进度百分比 0-100',
    `cursor_update_time` DATETIME NULL COMMENT '增量游标时间',
    `auto_switch_alias` TINYINT NOT NULL DEFAULT 1 COMMENT '是否自动切换别名',
    `operator_user_id` BIGINT UNSIGNED NULL COMMENT '操作人用户ID',
    `started_at` DATETIME NULL COMMENT '开始时间',
    `finished_at` DATETIME NULL COMMENT '完成时间',
    `last_error` VARCHAR(2000) NULL COMMENT '最后错误信息',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_t_vector_build_task_no` (`task_no`),
    KEY `idx_t_vector_build_task_type_status` (`index_type`, `status`),
    KEY `idx_t_vector_build_task_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='向量构建任务表';

CREATE TABLE IF NOT EXISTS `agent_file` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `file_name` VARCHAR(255) NOT NULL COMMENT '文件名',
    `file_type` VARCHAR(32) NOT NULL COMMENT '文件类型',
    `oss_url` VARCHAR(1000) NOT NULL COMMENT '文件存储地址（OSS/可访问URL）',
    `file_size` BIGINT UNSIGNED NOT NULL COMMENT '文件大小（字节）',
    `upload_user_id` BIGINT UNSIGNED NOT NULL COMMENT '上传用户ID',
    `upload_user` VARCHAR(64) NOT NULL COMMENT '上传人用户名',
    `upload_time` DATETIME NOT NULL COMMENT '上传时间',
    `parse_status` TINYINT NOT NULL DEFAULT 0 COMMENT '解析状态:0未解析,1解析中,2解析成功,3解析失败',
    `parse_task_no` VARCHAR(64) NOT NULL COMMENT '解析任务号',
    `parse_error` VARCHAR(1000) NULL COMMENT '解析错误信息',
    `parsed_at` DATETIME NULL COMMENT '解析完成时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_file_parse_task_no` (`parse_task_no`),
    KEY `idx_agent_file_upload_user` (`upload_user_id`),
    KEY `idx_agent_file_status_upload_time` (`parse_status`, `upload_time`),
    KEY `idx_agent_file_name` (`file_name`(100)),
    CONSTRAINT `fk_agent_file_upload_user_id` FOREIGN KEY (`upload_user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件上传记录表';

CREATE TABLE IF NOT EXISTS `conversation_file_rel` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `conversation_id` BIGINT UNSIGNED NOT NULL COMMENT '会话ID',
    `file_id` BIGINT UNSIGNED NOT NULL COMMENT '文件ID',
    `bind_source` VARCHAR(32) NOT NULL DEFAULT 'AGENT_QUERY' COMMENT '绑定来源',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_conversation_file_rel_conv_file` (`conversation_id`, `file_id`),
    KEY `idx_conversation_file_rel_file_id` (`file_id`),
    KEY `idx_conversation_file_rel_conversation_id` (`conversation_id`),
    CONSTRAINT `fk_conversation_file_rel_conversation_id` FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`),
    CONSTRAINT `fk_conversation_file_rel_file_id` FOREIGN KEY (`file_id`) REFERENCES `agent_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会话文件关联表';

CREATE TABLE IF NOT EXISTS `agent_file_parse_result` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `file_id` BIGINT UNSIGNED NOT NULL COMMENT '文件ID',
    `parse_engine` VARCHAR(64) NOT NULL COMMENT '解析引擎',
    `parse_json` LONGTEXT NULL COMMENT 'OCR原始JSON',
    `md_content` LONGTEXT NULL COMMENT 'Markdown文本',
    `page_count` INT NOT NULL DEFAULT 0 COMMENT '页数',
    `parse_time` DATETIME NULL COMMENT '解析时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_file_parse_result_file_id` (`file_id`),
    KEY `idx_agent_file_parse_result_time` (`parse_time`),
    CONSTRAINT `fk_agent_file_parse_result_file_id` FOREIGN KEY (`file_id`) REFERENCES `agent_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件OCR解析结果表';

CREATE TABLE IF NOT EXISTS `agent_file_content` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `file_id` BIGINT UNSIGNED NOT NULL COMMENT '文件ID',
    `page_no` INT NOT NULL DEFAULT 1 COMMENT '页码',
    `content_type` VARCHAR(32) NOT NULL COMMENT '内容类型:title/paragraph/table/image/formula',
    `content_text` LONGTEXT NULL COMMENT '文本内容',
    `content_json` LONGTEXT NULL COMMENT '结构化JSON',
    `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    KEY `idx_agent_file_content_file_page` (`file_id`, `page_no`),
    KEY `idx_agent_file_content_file_sort` (`file_id`, `sort_no`),
    CONSTRAINT `fk_agent_file_content_file_id` FOREIGN KEY (`file_id`) REFERENCES `agent_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件结构化内容表';

CREATE TABLE IF NOT EXISTS `agent_vector_chunk` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `file_id` BIGINT UNSIGNED NOT NULL COMMENT '文件ID',
    `chunk_text` LONGTEXT NOT NULL COMMENT '分块文本',
    `page_no` INT NOT NULL DEFAULT 1 COMMENT '页码',
    `vector_id` VARCHAR(128) NOT NULL COMMENT '向量文档ID',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否,1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_vector_chunk_vector_id` (`vector_id`),
    KEY `idx_agent_vector_chunk_file_page` (`file_id`, `page_no`),
    CONSTRAINT `fk_agent_vector_chunk_file_id` FOREIGN KEY (`file_id`) REFERENCES `agent_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件RAG向量分块表';
