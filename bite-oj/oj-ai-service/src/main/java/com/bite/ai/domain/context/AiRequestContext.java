package com.bite.ai.domain.context;

public record AiRequestContext(
        Long userId,
        String ip,
        String authorization
) {
}
