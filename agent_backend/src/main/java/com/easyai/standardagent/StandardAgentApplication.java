package com.easyai.standardagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;

/**
 * 应用启动入口。
 */
@SpringBootApplication
@EnableKafka
public class StandardAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(StandardAgentApplication.class, args);
    }
}
