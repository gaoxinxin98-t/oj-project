package com.bite.ai.domain.vo;

import java.util.List;

public record AiLogPageResponse(
        Long total,
        List<AiLogRecord> rows
) {
}
