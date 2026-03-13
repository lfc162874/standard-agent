package com.easyai.standardagent.vector;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 文本分片处理器。
 * 优先按句子边界切分，避免在句子中间截断。
 */
@Component
public class ChunkProcessor {

    private final VectorProperties vectorProperties;

    public ChunkProcessor(VectorProperties vectorProperties) {
        this.vectorProperties = vectorProperties;
    }

    /**
     * 按语义片段切分文本。
     */
    public List<TextChunk> split(String text) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }

        int maxChars = Math.max(200, vectorProperties.getChunkMaxChars());
        String normalized = text.replace("\r\n", "\n").trim();
        List<String> sentences = splitToSentences(normalized);

        List<TextChunk> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int chunkIndex = 0;

        for (String sentence : sentences) {
            if (!StringUtils.hasText(sentence)) {
                continue;
            }

            String trimmed = sentence.trim();
            if (trimmed.length() > maxChars) {
                if (!current.isEmpty()) {
                    chunks.add(new TextChunk(chunkIndex++, current.toString().trim()));
                    current.setLength(0);
                }
                int start = 0;
                while (start < trimmed.length()) {
                    int end = Math.min(start + maxChars, trimmed.length());
                    chunks.add(new TextChunk(chunkIndex++, trimmed.substring(start, end).trim()));
                    start = end;
                }
                continue;
            }

            if (current.length() == 0) {
                current.append(trimmed);
                continue;
            }

            if (current.length() + 1 + trimmed.length() <= maxChars) {
                current.append('\n').append(trimmed);
            } else {
                chunks.add(new TextChunk(chunkIndex++, current.toString().trim()));
                current.setLength(0);
                current.append(trimmed);
            }
        }

        if (!current.isEmpty()) {
            chunks.add(new TextChunk(chunkIndex, current.toString().trim()));
        }
        return chunks;
    }

    private List<String> splitToSentences(String text) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            current.append(ch);
            if (ch == '\n' || ch == '。' || ch == '！' || ch == '？' || ch == ';' || ch == '；' || ch == '.') {
                result.add(current.toString());
                current.setLength(0);
            }
        }
        if (!current.isEmpty()) {
            result.add(current.toString());
        }
        return result;
    }
}
