package com.bite.ai.domain.dto;

import jakarta.validation.constraints.NotNull;

public record SubmissionAnalyzeRequest(
        @NotNull Long questionId,
        @NotNull Long submissionId
) {
}
