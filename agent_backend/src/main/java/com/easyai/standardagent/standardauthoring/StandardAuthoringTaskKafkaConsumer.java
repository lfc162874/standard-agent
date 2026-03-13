package com.easyai.standardagent.standardauthoring;

import com.easyai.standardagent.service.StandardAuthoringService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 标准编写任务 Kafka 消费者。
 * 仅负责监听与日志，不承载具体业务处理逻辑。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StandardAuthoringTaskKafkaConsumer {

    private final StandardAuthoringService standardAuthoringService;

    /**
     * 监听标准编写任务消息并委托到服务层处理。
     */
    @KafkaListener(
        id = "standardAuthoringTaskConsumer",
        topics = "${agent.standard-authoring.queue.topic:agent.standard.authoring.task}",
        groupId = "${agent.standard-authoring.queue.group-id:standard-agent-authoring-workers}",
        autoStartup = "${agent.standard-authoring.queue.consumer-enabled:true}",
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
            "【标准编写Kafka监听命中】id=standardAuthoringTaskConsumer, topic={}, partition={}, offset={}, 含义=监听器已收到标准编写任务消息",
            topic, partition, offset
        );
        if (log.isDebugEnabled()) {
            log.debug("【标准编写Kafka消息体】payload={}, 含义=待消费任务载荷", payload);
        }
        standardAuthoringService.consumeTaskMessage(payload);
    }
}
