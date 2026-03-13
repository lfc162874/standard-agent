package com.easyai.standardagent.fileparse;

import com.easyai.standardagent.service.FileParseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 文件解析任务 Kafka 消费者。
 * 仅负责监听消息并委托业务服务执行，避免在监听器中堆叠业务逻辑。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileParseTaskKafkaConsumer {

    private final FileParseService fileParseService;

    /**
     * 监听文件解析任务消息。
     */
    @KafkaListener(
        id = "fileParseTaskConsumer",
        topics = "${agent.file.queue.topic:file_parse_topic}",
        groupId = "${agent.file.queue.group-id:standard-agent-file-parsers}",
        autoStartup = "${agent.file.queue.consumer-enabled:true}",
        properties = {
            "auto.offset.reset=earliest"
        }
    )
    public void onMessage(
        String payload,
        @Header(name = KafkaHeaders.RECEIVED_TOPIC, required = false) String topic,
        @Header(name = KafkaHeaders.RECEIVED_PARTITION, required = false) Integer partition,
        @Header(name = KafkaHeaders.OFFSET, required = false) Long offset
    ) {
        log.info(
            "【文件解析Kafka监听命中】id=fileParseTaskConsumer, topic={}, partition={}, offset={}, 含义=监听器已收到文件解析任务消息",
            topic, partition, offset
        );
        if (log.isDebugEnabled()) {
            log.debug("【文件解析Kafka消息体】payload={}, 含义=待消费的任务载荷", payload);
        }
        fileParseService.consumeParseTaskMessage(payload);
    }
}
