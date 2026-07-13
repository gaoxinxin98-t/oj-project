package com.bite.ai.domain.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AdminKnowledgeSearchRequest(
        @NotBlank(message = "query is required")
        String query,

        @Min(value = 1, message = "topK must be greater than 0")
        @Max(value = 20, message = "topK must be less than or equal to 20")
        Integer topK,

        @DecimalMin(value = "0.0", message = "similarityThreshold must be greater than or equal to 0")
        @DecimalMax(value = "1.0", message = "similarityThreshold must be less than or equal to 1")
        Double similarityThreshold
) {
}
