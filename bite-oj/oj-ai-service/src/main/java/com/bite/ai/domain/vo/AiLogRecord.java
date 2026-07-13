package com.bite.ai.domain.vo;

import java.time.LocalDateTime;

public record AiLogRecord(
        Long id,
        Long userId,
        String ip,
        String scene,
        Long questionId,
        Long submissionId,
        String provider,
        String modelName,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        String status,
        String errorMessage,
        Long latencyMs,
        LocalDateTime createdTime
) {
}
