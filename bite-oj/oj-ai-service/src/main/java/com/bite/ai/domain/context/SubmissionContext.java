package com.bite.ai.domain.context;

public record SubmissionContext(
        Long submissionId,
        Long questionId,
        Long userId,
        Long examId,
        Integer programType,
        String userCode,
        String exeMessage,
        String caseJudgeRes
) {
}
