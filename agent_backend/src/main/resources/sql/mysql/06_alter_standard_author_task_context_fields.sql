-- 标准编写任务表增量字段脚本（兼容 MySQL 5.7+）
-- 用途：给已存在的 t_standard_author_task 增加上下文字段，保证异步执行可恢复。

USE `db_standard_agent`;

-- 注意：
-- 部分 MySQL 版本不支持 "ADD COLUMN IF NOT EXISTS" 语法。
-- 这里改为 information_schema + 动态 SQL，保证可重复执行且兼容性更好。

SET @db_name := DATABASE();

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_task'
              AND COLUMN_NAME = 'conversation_id'
        ),
        'SELECT ''skip add conversation_id''',
        'ALTER TABLE `t_standard_author_task` ADD COLUMN `conversation_id` BIGINT UNSIGNED NULL COMMENT ''关联会话ID'' AFTER `mode`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_task'
              AND COLUMN_NAME = 'file_ids_json'
        ),
        'SELECT ''skip add file_ids_json''',
        'ALTER TABLE `t_standard_author_task` ADD COLUMN `file_ids_json` VARCHAR(2000) NULL COMMENT ''参与编写的文件ID列表JSON'' AFTER `conversation_id`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_task'
              AND COLUMN_NAME = 'auto_export_word'
        ),
        'SELECT ''skip add auto_export_word''',
        'ALTER TABLE `t_standard_author_task` ADD COLUMN `auto_export_word` TINYINT NOT NULL DEFAULT 1 COMMENT ''是否自动导出Word:1是,0否'' AFTER `file_ids_json`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_task'
              AND COLUMN_NAME = 'model_name'
        ),
        'SELECT ''skip add model_name''',
        'ALTER TABLE `t_standard_author_task` ADD COLUMN `model_name` VARCHAR(64) NULL COMMENT ''执行模型名称'' AFTER `auto_export_word`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_task'
              AND COLUMN_NAME = 'composed_document_json'
        ),
        'SELECT ''skip add composed_document_json''',
        'ALTER TABLE `t_standard_author_task` ADD COLUMN `composed_document_json` LONGTEXT NULL COMMENT ''编排后的完整文稿JSON'' AFTER `review_report_json`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
