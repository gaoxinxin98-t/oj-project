package com.bite.ai.domain.vo;

import java.util.List;

public record AdminKnowledgeImportResponse(
        String docId,
        int chunkCount,
        List<String> documentIds
) {
}
