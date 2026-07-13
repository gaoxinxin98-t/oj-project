package com.bite.ai.domain.dto;

import jakarta.validation.constraints.NotNull;

public record QuestionExplainRequest(
        @NotNull Long questionId,
        Long examId
) {
}
