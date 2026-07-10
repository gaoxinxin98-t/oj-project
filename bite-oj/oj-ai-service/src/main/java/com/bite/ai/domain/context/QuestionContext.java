package com.bite.ai.domain.context;

public record QuestionContext(
        Long questionId,
        String title,
        Integer difficulty,
        Long timeLimit,
        Long spaceLimit,
        String content,
        String questionCase
) {
}
