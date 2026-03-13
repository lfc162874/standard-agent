-- 文件解析模块建表脚本（MySQL 8+）
-- 说明：
-- 1) 数据库名固定为 db_standard_agent
-- 2) 本脚本仅包含文件解析模块相关表，支持增量执行
-- 3) 若主库已存在相关外键，请确保先有 t_user 表

USE `db_standard_agent`;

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
