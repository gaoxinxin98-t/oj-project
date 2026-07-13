package com.bite.ai.domain.vo;

import java.util.List;

public record AdminKnowledgeDeleteResponse(
        int deletedCount,
        List<String> documentIds
) {
}
