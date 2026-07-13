package com.bite.ai.domain.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record QuestionHintRequest(
        @NotNull Long questionId,
        @NotNull @Min(1) @Max(3) Integer level,
        Long examId
) {
}
