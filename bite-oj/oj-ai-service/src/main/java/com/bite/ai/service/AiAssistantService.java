package com.bite.ai.service;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.QuestionExplainRequest;
import com.bite.ai.domain.dto.QuestionHintRequest;
import com.bite.ai.domain.dto.SubmissionAnalyzeRequest;
import com.bite.ai.domain.vo.AiResponse;
import reactor.core.publisher.Flux;

public interface AiAssistantService {

    AiResponse explainQuestion(AiRequestContext requestContext, QuestionExplainRequest request);

    AiResponse hintQuestion(AiRequestContext requestContext, QuestionHintRequest request);

    AiResponse analyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request);

    Flux<String> streamExplainQuestion(AiRequestContext requestContext, QuestionExplainRequest request);

    Flux<String> streamAnalyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request);
}
