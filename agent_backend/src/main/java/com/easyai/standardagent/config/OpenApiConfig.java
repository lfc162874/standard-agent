package com.easyai.standardagent.config;

import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 文档配置。
 */
@Configuration
public class OpenApiConfig {

    /**
     * 构建基础接口文档信息。
     */
    @Bean
    public OpenAPI standardAgentOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Easy标准智能体后端 API")
                .description("Easy标准智能体后端接口文档")
                .version("v1"))
            .externalDocs(new ExternalDocumentation()
                .description("项目文档")
                .url("https://example.com/docs"));
    }
}
