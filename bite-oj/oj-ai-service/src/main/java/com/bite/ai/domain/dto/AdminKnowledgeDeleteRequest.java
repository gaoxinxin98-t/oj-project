package com.bite.ai.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AdminKnowledgeDeleteRequest(
        @NotEmpty(message = "documentIds is required")
        List<@NotBlank(message = "documentId is required") String> documentIds
) {
}
