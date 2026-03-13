package com.easyai.standardagent.ai;

import java.util.function.Consumer;

/**
 * 模型调用网关接口。
 */
public interface ModelGateway {

    /**
     * 单次生成（非流式）。
     */
    String generate(String prompt);

    /**
     * 按模型名称生成（默认兼容实现）。
     * 当前实现可忽略 modelName，后续可按该参数路由多模型。
     */
    default String generate(String prompt, String modelName) {
        return generate(prompt);
    }

    /**
     * 流式生成。
     * 每收到一段模型输出即回调 chunkConsumer，供上层通过 SSE 推送给前端。
     */
    void generateStream(String prompt, Consumer<String> chunkConsumer);

    /**
     * 按模型名称流式生成（默认兼容实现）。
     */
    default void generateStream(String prompt, String modelName, Consumer<String> chunkConsumer) {
        generateStream(prompt, chunkConsumer);
    }
}
