package com.bite.ai.domain.dto;

import jakarta.validation.constraints.NotBlank;

public record AdminQuestionOptimizeRequest(
        Long questionId,

        @NotBlank(message = "title is required")
        String title,

        Integer difficulty,

        Long timeLimit,

        Long spaceLimit,

        @NotBlank(message = "content is required")
        String content
) {
}
