package com.bite.ai.service;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.QuestionExplainRequest;
import com.bite.ai.domain.dto.QuestionHintRequest;
import com.bite.ai.domain.dto.SubmissionAnalyzeRequest;
import com.bite.ai.domain.vo.AiResponse;

public interface AiAssistantService {

    AiResponse explainQuestion(AiRequestContext requestContext, QuestionExplainRequest request);

    AiResponse hintQuestion(AiRequestContext requestContext, QuestionHintRequest request);

    AiResponse analyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request);
}
