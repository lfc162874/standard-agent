package com.easyai.standardagent.fileparse;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 文件解析模块配置。
 * 统一绑定 {@code agent.file.*}，用于控制上传、OCR、异步任务与向量入库行为。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.file")
public class FileParseProperties {

    /**
     * 模块总开关。
     */
    private boolean enabled = true;

    /**
     * 单文件最大大小（字节），默认 50MB。
     */
    private long maxFileSize = 50L * 1024L * 1024L;

    /**
     * 允许上传的扩展名（小写，无点号）。
     */
    private List<String> allowedExtensions = List.of("pdf", "jpg", "jpeg", "png");

    /**
     * 存储配置。
     */
    private Storage storage = new Storage();

    /**
     * OCR 配置。
     */
    private Ocr ocr = new Ocr();

    /**
     * Kafka 队列配置。
     */
    private Queue queue = new Queue();

    /**
     * 向量入库配置。
     */
    private Vector vector = new Vector();

    @Data
    public static class Storage {

        /**
         * 存储实现类型：oss（默认）或 local。
         */
        private String provider = "oss";

        /**
         * 本地存储根目录（local 模式生效）。
         */
        private String localBaseDir = "/tmp/standard-agent-file-storage";

        /**
         * OSS Endpoint，例如 oss-cn-hangzhou.aliyuncs.com。
         */
        private String endpoint;

        /**
         * OSS Bucket 名称。
         */
        private String bucketName;

        /**
         * OSS AccessKeyId。
         */
        private String accessKeyId;

        /**
         * OSS AccessKeySecret。
         */
        private String accessKeySecret;

        /**
         * OSS STS 临时凭证（可选）。
         */
        private String securityToken;

        /**
         * 对外访问 URL 前缀（可选，优先使用；如绑定自定义域名）。
         */
        private String publicUrlPrefix;

        /**
         * 对象路径根前缀（符合方案中的 /agent-file/{year}/{month}/...）。
         */
        private String objectPrefix = "/agent-file";
    }

    @Data
    public static class Ocr {

        /**
         * GLM OCR API 地址前缀。
         */
        private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";

        /**
         * GLM OCR 模型名称。
         */
        private String model = "glm-ocr";

        /**
         * API Key（建议通过环境变量注入）。
         */
        private String apiKey;

        /**
         * OCR 请求超时（毫秒）。
         */
        private int timeoutMs = 45000;

        /**
         * 是否启用 Mock OCR。
         * 本地无外网或无 key 时可开启，便于联调流程。
         */
        private boolean mockEnabled = false;
    }

    @Data
    public static class Queue {

        /**
         * 文件解析任务 Topic。
         */
        private String topic = "file_parse_topic";

        /**
         * 文件解析任务消费组。
         */
        private String groupId = "standard-agent-file-parsers";

        /**
         * 是否启用消费者。
         */
        private boolean consumerEnabled = true;

        /**
         * Topic 分区数（自动建Topic时使用）。
         */
        private int partitions = 1;

        /**
         * Topic 副本数（自动建Topic时使用）。
         */
        private short replicas = 1;
    }

    @Data
    public static class Vector {

        /**
         * 文件向量索引名称。
         */
        private String indexName = "standard_file_vector_index";
    }
}
