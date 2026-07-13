package com.bite.ai.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record AdminKnowledgeImportRequest(
        String docId,

        @NotBlank(message = "title is required")
        String title,

        String docType,

        String sourceRef,

        @NotBlank(message = "content is required")
        @Size(max = 100000, message = "content is too long")
        String content,

        Map<String, Object> metadata
) {
}
