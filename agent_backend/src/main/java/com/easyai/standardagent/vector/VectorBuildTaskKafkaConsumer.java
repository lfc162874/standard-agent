package com.easyai.standardagent.vector;

import com.easyai.standardagent.service.impl.VectorMaintenanceServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 向量构建任务 Kafka 消费者。
 * 该组件仅负责接收消息与打印链路日志，具体业务处理委托给 VectorMaintenanceServiceImpl。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorBuildTaskKafkaConsumer {

    private final VectorMaintenanceServiceImpl vectorMaintenanceService;

    /**
     * 监听向量构建任务消息。
     * 监听器与业务实现拆分，避免事务/AOP代理干扰监听器生命周期。
     */
    @KafkaListener(
        id = "vectorBuildTaskConsumer",
        topics = "${agent.vector.queue.topic:agent.vector.build.task}",
        groupId = "${agent.vector.queue.group-id:standard-agent-vector-builders-v2}",
        autoStartup = "${agent.vector.queue.consumer-enabled:true}",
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
            "【Kafka监听命中】id=vectorBuildTaskConsumer, topic={}, partition={}, offset={}, 含义=监听器已收到消息，准备进入任务处理",
            topic, partition, offset
        );
        if (log.isDebugEnabled()) {
            log.debug("【Kafka监听消息体】payload={}, 含义=原始任务消息", payload);
        }
        vectorMaintenanceService.consumeBuildTaskMessage(payload);
    }
}
