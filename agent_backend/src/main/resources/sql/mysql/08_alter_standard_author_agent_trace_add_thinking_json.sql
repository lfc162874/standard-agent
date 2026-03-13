-- 标准编写智能体轨迹表增量字段脚本（兼容 MySQL 5.7+）
-- 用途：给已存在的 t_standard_author_agent_trace 增加 thinking_json 字段。

USE `db_standard_agent`;

SET @db_name := DATABASE();

SET @sql := (
    SELECT IF (
        EXISTS (
            SELECT 1
            FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 't_standard_author_agent_trace'
              AND COLUMN_NAME = 'thinking_json'
        ),
        'SELECT ''skip add thinking_json''',
        'ALTER TABLE `t_standard_author_agent_trace` ADD COLUMN `thinking_json` LONGTEXT NULL COMMENT ''思考过程JSON（结构化轨迹）'' AFTER `output_summary`'
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

