package com.easyai.standardagent.vector;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * 基于 Spring AI EmbeddingModel 的向量生成实现。
 * 当未注入 EmbeddingModel 时，回退到稳定的伪向量实现，确保前端维护流程可用。
 */
@Slf4j
@Component
public class SpringAiVectorEmbeddingService implements VectorEmbeddingService {

    private final EmbeddingModel embeddingModel;
    private final VectorProperties vectorProperties;

    public SpringAiVectorEmbeddingService(ObjectProvider<EmbeddingModel> embeddingModelProvider,
                                          VectorProperties vectorProperties) {
        this.embeddingModel = embeddingModelProvider.getIfAvailable();
        this.vectorProperties = vectorProperties;
    }

    @Override
    public float[] embed(String text) {
        if (!StringUtils.hasText(text)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "向量化文本不能为空");
        }

        if (embeddingModel == null) {
            return buildFallbackVector(text);
        }

        int retries = Math.max(1, vectorProperties.getEmbeddingRetryTimes());
        long baseDelay = Math.max(50L, vectorProperties.getEmbeddingRetryBaseDelayMs());

        for (int attempt = 1; attempt <= retries; attempt++) {
            try {
                float[] vector = embeddingModel.embed(text);
                if (vector == null || vector.length == 0) {
                    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Embedding 返回空向量");
                }
                return vector;
            } catch (Exception ex) {
                if (attempt >= retries) {
                    log.error("Embedding 调用失败，已达到最大重试次数。attempt={}", attempt, ex);
                    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Embedding 调用失败：" + ex.getMessage());
                }
                long sleepMs = baseDelay * (1L << (attempt - 1));
                log.warn("Embedding 调用失败，准备重试。attempt={}, sleepMs={}", attempt, sleepMs, ex);
                sleepQuietly(sleepMs);
            }
        }

        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Embedding 调用失败");
    }

    private float[] buildFallbackVector(String text) {
        int dims = Math.max(8, vectorProperties.getEmbeddingDims());
        float[] vector = new float[dims];
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        long seed = 0L;
        for (byte b : bytes) {
            seed = seed * 131 + (b & 0xff);
        }
        Random random = new Random(seed);
        for (int i = 0; i < dims; i++) {
            vector[i] = (random.nextFloat() - 0.5f) * 2f;
        }
        return vector;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Embedding 重试等待被中断");
        }
    }
}
