package com.bite.ai.service;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.AdminCaseGenerateRequest;
import com.bite.ai.domain.dto.AdminQuestionOptimizeRequest;
import com.bite.ai.domain.dto.AdminSolutionGenerateRequest;
import com.bite.ai.domain.dto.AdminTagRecommendRequest;
import com.bite.ai.domain.vo.AiResponse;
import reactor.core.publisher.Flux;

public interface AiAdminAssistantService {

    AiResponse optimizeQuestion(AiRequestContext requestContext, String userIdentity,
                                AdminQuestionOptimizeRequest request);

    AiResponse recommendTags(AiRequestContext requestContext, String userIdentity,
                             AdminTagRecommendRequest request);

    AiResponse generateSolution(AiRequestContext requestContext, String userIdentity,
                                AdminSolutionGenerateRequest request);

    AiResponse generateCases(AiRequestContext requestContext, String userIdentity,
                             AdminCaseGenerateRequest request);

    Flux<String> streamGenerateSolution(AiRequestContext requestContext, String userIdentity,
                                        AdminSolutionGenerateRequest request);
}
