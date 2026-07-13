package com.bite.ai.domain.vo;

import java.util.List;
import java.util.Map;

public record AdminKnowledgeSearchResponse(
        List<Result> results
) {

    public record Result(
            String id,
            String text,
            Double score,
            Map<String, Object> metadata
    ) {
    }
}
