package com.bite.ai.service;

import com.bite.ai.client.FriendContextClient;
import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.context.QuestionContext;
import com.bite.ai.domain.context.SubmissionContext;
import com.bite.ai.domain.dto.QuestionExplainRequest;
import com.bite.ai.domain.dto.QuestionHintRequest;
import com.bite.ai.domain.dto.SubmissionAnalyzeRequest;
import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiResponse;
import com.bite.ai.exception.AiException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class ChatAiAssistantService implements AiAssistantService {

    private final ChatClient chatClient;

    private final AiProperties properties;

    private final FriendContextClient friendContextClient;

    private final PromptService promptService;

    private final RateLimitService rateLimitService;

    private final AiRequestLogService logService;

    public ChatAiAssistantService(ChatClient.Builder chatClientBuilder,
                                  AiProperties properties,
                                  FriendContextClient friendContextClient,
                                  PromptService promptService,
                                  RateLimitService rateLimitService,
                                  AiRequestLogService logService) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.friendContextClient = friendContextClient;
        this.promptService = promptService;
        this.rateLimitService = rateLimitService;
        this.logService = logService;
    }

    @Override
    public AiResponse explainQuestion(AiRequestContext requestContext, QuestionExplainRequest request) {
        prepare(requestContext);
        QuestionContext context = friendContextClient.getQuestionContext(requestContext, request.questionId());
        String answer = callModel(promptService.buildQuestionExplainPrompt(context));
        AiResponse response = response(AiScene.QUESTION_EXPLAIN, answer);
        logService.success(requestContext.userId(), requestContext.ip(), AiScene.QUESTION_EXPLAIN, request.questionId(), null, response);
        return response;
    }

    @Override
    public AiResponse hintQuestion(AiRequestContext requestContext, QuestionHintRequest request) {
        prepare(requestContext);
        QuestionContext context = friendContextClient.getQuestionContext(requestContext, request.questionId());
        String answer = callModel(promptService.buildQuestionHintPrompt(context, request.level()));
        AiResponse response = response(AiScene.QUESTION_HINT, answer);
        logService.success(requestContext.userId(), requestContext.ip(), AiScene.QUESTION_HINT, request.questionId(), null, response);
        return response;
    }

    @Override
    public AiResponse analyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request) {
        prepare(requestContext);
        QuestionContext questionContext = friendContextClient.getQuestionContext(requestContext, request.questionId());
        SubmissionContext submissionContext = friendContextClient.getSubmissionContext(
                requestContext, request.questionId(), request.submissionId());
        validateSubmissionOwner(requestContext.userId(), submissionContext);
        validateCodeLength(submissionContext.userCode());
        String answer = callModel(promptService.buildSubmissionAnalyzePrompt(questionContext, submissionContext));
        AiResponse response = response(AiScene.SUBMISSION_ANALYZE, answer);
        logService.success(requestContext.userId(), requestContext.ip(), AiScene.SUBMISSION_ANALYZE, request.questionId(), request.submissionId(), response);
        return response;
    }

    private void prepare(AiRequestContext requestContext) {
        if (!properties.isEnabled() || !properties.isUserEnabled()) {
            throw new AiException("AI assistant is disabled");
        }
        if (!StringUtils.hasText(requestContext.authorization())) {
            throw new AiException("Authorization header is required");
        }
        rateLimitService.check(requestContext.userId(), requestContext.ip());
    }

    private String callModel(String userPrompt) {
        return chatClient.prompt()
                .system(promptService.systemPrompt())
                .user(userPrompt)
                .call()
                .content();
    }

    private AiResponse response(AiScene scene, String answer) {
        return new AiResponse(scene.name(), answer, properties.getModel(), 0, 0, null);
    }

    private void validateSubmissionOwner(Long userId, SubmissionContext context) {
        if (context.userId() == null || !context.userId().equals(userId)) {
            throw new AiException("Submission does not belong to current user");
        }
    }

    private void validateCodeLength(String code) {
        if (StringUtils.hasText(code) && code.length() > properties.getMaxInputCodeLength()) {
            throw new AiException("Submitted code is too long for AI analysis");
        }
    }
}
