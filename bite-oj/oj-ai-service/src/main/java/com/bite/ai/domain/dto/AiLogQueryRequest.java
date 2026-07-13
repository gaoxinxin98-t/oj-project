package com.bite.ai.domain.dto;

public record AiLogQueryRequest(
        Integer pageNum,
        Integer pageSize,
        Long userId,
        Long questionId,
        String scene,
        String status,
        String startTime,
        String endTime
) {
}
