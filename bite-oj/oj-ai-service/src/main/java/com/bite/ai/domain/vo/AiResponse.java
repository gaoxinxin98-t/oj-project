package com.bite.ai.domain.vo;

public record AiResponse(
        String scene,
        String answer,
        String model,
        Integer promptTokens,
        Integer completionTokens,
        Long requestId
) {
}
