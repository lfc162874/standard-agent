package com.easyai.standardagent.standardauthoring;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 标准编写模块配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.standard-authoring")
public class StandardAuthoringProperties {

    /**
     * 模块总开关。
     */
    private boolean enabled = true;

    /**
     * 章节并行最大并发度。
     */
    private int maxSectionParallelism = 4;

    /**
     * 默认检索 topK。
     */
    private int defaultTopK = 8;

    /**
     * 单章节超时（秒）。
     */
    private int sectionTimeoutSeconds = 120;

    /**
     * 任务总超时（秒）。
     */
    private int taskTimeoutSeconds = 1800;

    /**
     * 异步队列配置。
     */
    private Queue queue = new Queue();

    /**
     * 导出配置。
     */
    private Export export = new Export();

    @Data
    public static class Queue {

        /**
         * Kafka topic 名称。
         */
        private String topic = "agent.standard.authoring.task";

        /**
         * Kafka 消费组。
         */
        private String groupId = "standard-agent-authoring-workers";

        /**
         * 是否启用消费者。
         */
        private boolean consumerEnabled = true;

        /**
         * Topic 分区数（自动建 Topic 时使用）。
         */
        private int partitions = 1;

        /**
         * Topic 副本数（自动建 Topic 时使用）。
         */
        private short replicas = 1;
    }

    @Data
    public static class Export {

        /**
         * 模板路径（当前可选，仅作为文档和后续扩展占位）。
         */
        private String templatePath = "classpath:templates/standard_template.docx";

        /**
         * 导出文件对象前缀。
         */
        private String objectPrefix = "/standard/generated";
    }
}
