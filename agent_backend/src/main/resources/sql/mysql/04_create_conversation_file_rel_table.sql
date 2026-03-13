-- 会话与文件关联表建表脚本（MySQL 8+）
-- 用途：将会话上下文与实际命中文件建立多对多关联关系

USE `db_standard_agent`;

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
