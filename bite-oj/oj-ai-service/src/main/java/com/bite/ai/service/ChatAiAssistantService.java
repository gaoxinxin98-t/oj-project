package com.bite.ai.service;

import com.bite.ai.client.FriendContextClient;
import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.context.QuestionContext;
import com.bite.ai.domain.context.SubmissionContext;
import com.bite.ai.domain.dto.QuestionExplainRequest;
import com.bite.ai.domain.dto.QuestionHintRequest;
import com.bite.ai.domain.dto.SubmissionAnalyzeRequest;
import com.bite.ai.domain.dto.AdminCaseGenerateRequest;
import com.bite.ai.domain.dto.AdminQuestionOptimizeRequest;
import com.bite.ai.domain.dto.AdminSolutionGenerateRequest;
import com.bite.ai.domain.dto.AdminTagRecommendRequest;
import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiResponse;
import com.bite.ai.exception.AiException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

@Service
public class ChatAiAssistantService implements AiAssistantService, AiAdminAssistantService {

    private static final String ADMIN_IDENTITY = "2";

    private final ChatClient chatClient;

    private final AiProperties properties;

    private final FriendContextClient friendContextClient;

    private final PromptService promptService;

    private final RateLimitService rateLimitService;

    private final AiRequestLogService logService;

    private final KnowledgeService knowledgeService;

    public ChatAiAssistantService(ChatClient.Builder chatClientBuilder,
                                  AiProperties properties,
                                  FriendContextClient friendContextClient,
                                  PromptService promptService,
                                  RateLimitService rateLimitService,
                                  AiRequestLogService logService,
                                  KnowledgeService knowledgeService) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.friendContextClient = friendContextClient;
        this.promptService = promptService;
        this.rateLimitService = rateLimitService;
        this.logService = logService;
        this.knowledgeService = knowledgeService;
    }

    @Override
    public AiResponse explainQuestion(AiRequestContext requestContext, QuestionExplainRequest request) {
        AiScene scene = AiScene.QUESTION_EXPLAIN;
        long startTime = System.currentTimeMillis();
        try {
            // 三个 AI 场景保持同一条主流程：校验 -> 上下文 -> Prompt -> 模型 -> 日志。
            // 1. 校验开关、登录态请求头和限流。
            prepare(requestContext);
            // 2. 题目解释在考试场景默认禁用。
            validateExamScene(request.examId());
            // 3. 从 oj-friend 获取脱敏后的题目上下文。
            QuestionContext context = friendContextClient.getQuestionContext(requestContext, request.questionId());
            // 4. 构造题目解释 Prompt 并调用模型。
            ModelCallResult result = callModel(enhancePrompt(context.title(), context.content(),
                    promptService.buildQuestionExplainPrompt(context)));
            AiResponse response = response(scene, result);
            // 5. 成功写入 AI 调用日志，生成 requestId 便于排查。
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            // 失败也落日志，便于排查模型异常、上下文异常或限流拒绝。
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse hintQuestion(AiRequestContext requestContext, QuestionHintRequest request) {
        AiScene scene = AiScene.QUESTION_HINT;
        long startTime = System.currentTimeMillis();
        try {
            // 1. 所有用户端 AI 请求先经过统一门禁。
            prepare(requestContext);
            // 2. 考试场景不允许绕过前端直接请求提示。
            validateExamScene(request.examId());
            // 3. 提示只需要题目上下文和提示等级，不读取提交代码。
            QuestionContext context = friendContextClient.getQuestionContext(requestContext, request.questionId());
            // 4. 根据 level 生成不同深度的提示 Prompt。
            ModelCallResult result = callModel(enhancePrompt(context.title(), context.content(),
                    promptService.buildQuestionHintPrompt(context, request.level())));
            AiResponse response = response(scene, result);
            // 5. 记录成功日志，响应里带回 requestId。
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse analyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request) {
        AiScene scene = AiScene.SUBMISSION_ANALYZE;
        long startTime = System.currentTimeMillis();
        try {
            // 1. 先做公共门禁，防止未登录、关闭开关或超限请求继续执行。
            prepare(requestContext);
            // 2. 错误分析需要同时读取题目上下文和提交上下文。
            QuestionContext questionContext = friendContextClient.getQuestionContext(requestContext, request.questionId());
            SubmissionContext submissionContext = friendContextClient.getSubmissionContext(
                    requestContext, request.questionId(), request.submissionId());
            // 3. 再次校验提交归属，避免分析他人的提交。
            validateSubmissionOwner(requestContext.userId(), submissionContext);
            // 4. 如果这次提交来自考试，默认拒绝 AI 分析。
            validateExamScene(submissionContext.examId());
            // 5. 限制用户代码长度，防止 prompt 过大或模型调用成本失控。
            validateCodeLength(submissionContext.userCode());
            // 6. 使用脱敏判题摘要和用户代码构造分析 Prompt。
            ModelCallResult result = callModel(enhancePrompt(questionContext.title(), questionContext.content(),
                    promptService.buildSubmissionAnalyzePrompt(questionContext, submissionContext)));
            AiResponse response = response(scene, result);
            // 7. 成功写日志，submissionId 会一起落库。
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), request.submissionId(), elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), request.submissionId(), elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public Flux<String> streamExplainQuestion(AiRequestContext requestContext, QuestionExplainRequest request) {
        AiScene scene = AiScene.QUESTION_EXPLAIN;
        long startTime = System.currentTimeMillis();
        try {
            prepare(requestContext);
            validateExamScene(request.examId());
            QuestionContext context = friendContextClient.getQuestionContext(requestContext, request.questionId());
            return streamModel(promptService.systemPrompt(), enhancePrompt(context.title(), context.content(),
                            promptService.buildQuestionExplainPrompt(context)))
                    .doOnComplete(() -> logService.success(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), null, elapsed(startTime), response(scene, new ModelCallResult("", 0, 0))))
                    .doOnError(exception -> logService.failure(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), null, elapsed(startTime), errorMessage(toRuntimeException(exception))));
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public Flux<String> streamAnalyzeSubmission(AiRequestContext requestContext, SubmissionAnalyzeRequest request) {
        AiScene scene = AiScene.SUBMISSION_ANALYZE;
        long startTime = System.currentTimeMillis();
        try {
            prepare(requestContext);
            QuestionContext questionContext = friendContextClient.getQuestionContext(requestContext, request.questionId());
            SubmissionContext submissionContext = friendContextClient.getSubmissionContext(
                    requestContext, request.questionId(), request.submissionId());
            validateSubmissionOwner(requestContext.userId(), submissionContext);
            validateExamScene(submissionContext.examId());
            validateCodeLength(submissionContext.userCode());
            return streamModel(promptService.systemPrompt(), enhancePrompt(questionContext.title(), questionContext.content(),
                            promptService.buildSubmissionAnalyzePrompt(questionContext, submissionContext)))
                    .doOnComplete(() -> logService.success(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), request.submissionId(), elapsed(startTime), response(scene, new ModelCallResult("", 0, 0))))
                    .doOnError(exception -> logService.failure(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), request.submissionId(), elapsed(startTime), errorMessage(toRuntimeException(exception))));
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), request.submissionId(), elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse optimizeQuestion(AiRequestContext requestContext, String userIdentity,
                                       AdminQuestionOptimizeRequest request) {
        AiScene scene = AiScene.ADMIN_QUESTION_OPTIMIZE;
        long startTime = System.currentTimeMillis();
        try {
            prepareAdmin(requestContext, userIdentity);
            ModelCallResult result = callModel(promptService.adminSystemPrompt(),
                    enhancePrompt(request.title(), request.content(), promptService.buildAdminQuestionOptimizePrompt(
                            request.title(),
                            request.difficulty(),
                            request.timeLimit(),
                            request.spaceLimit(),
                            request.content())));
            AiResponse response = response(scene, result);
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse recommendTags(AiRequestContext requestContext, String userIdentity,
                                    AdminTagRecommendRequest request) {
        AiScene scene = AiScene.ADMIN_TAG_RECOMMEND;
        long startTime = System.currentTimeMillis();
        try {
            prepareAdmin(requestContext, userIdentity);
            ModelCallResult result = callModel(promptService.adminSystemPrompt(),
                    enhancePrompt(request.title(), request.content(), promptService.buildAdminTagRecommendPrompt(
                            request.title(),
                            request.difficulty(),
                            request.timeLimit(),
                            request.spaceLimit(),
                            request.content())));
            AiResponse response = response(scene, result);
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse generateSolution(AiRequestContext requestContext, String userIdentity,
                                       AdminSolutionGenerateRequest request) {
        AiScene scene = AiScene.ADMIN_SOLUTION_GENERATE;
        long startTime = System.currentTimeMillis();
        try {
            prepareAdmin(requestContext, userIdentity);
            ModelCallResult result = callModel(promptService.adminSystemPrompt(),
                    enhancePrompt(request.title(), request.content(), promptService.buildAdminSolutionGeneratePrompt(
                            request.title(),
                            request.difficulty(),
                            request.timeLimit(),
                            request.spaceLimit(),
                            request.content(),
                            request.defaultCode(),
                            request.mainFuc())));
            AiResponse response = response(scene, result);
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public AiResponse generateCases(AiRequestContext requestContext, String userIdentity,
                                    AdminCaseGenerateRequest request) {
        AiScene scene = AiScene.ADMIN_CASE_GENERATE;
        long startTime = System.currentTimeMillis();
        try {
            prepareAdmin(requestContext, userIdentity);
            ModelCallResult result = callModel(promptService.adminSystemPrompt(),
                    enhancePrompt(request.title(), request.content(), promptService.buildAdminCaseGeneratePrompt(
                            request.title(),
                            request.difficulty(),
                            request.timeLimit(),
                            request.spaceLimit(),
                            request.content(),
                            request.questionCase())));
            AiResponse response = response(scene, result);
            Long requestId = logService.success(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), response);
            return withRequestId(response, requestId);
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    @Override
    public Flux<String> streamGenerateSolution(AiRequestContext requestContext, String userIdentity,
                                               AdminSolutionGenerateRequest request) {
        AiScene scene = AiScene.ADMIN_SOLUTION_GENERATE;
        long startTime = System.currentTimeMillis();
        try {
            prepareAdmin(requestContext, userIdentity);
            return streamModel(promptService.adminSystemPrompt(),
                    enhancePrompt(request.title(), request.content(), promptService.buildAdminSolutionGeneratePrompt(
                            request.title(),
                            request.difficulty(),
                            request.timeLimit(),
                            request.spaceLimit(),
                            request.content(),
                            request.defaultCode(),
                            request.mainFuc())))
                    .doOnComplete(() -> logService.success(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), null, elapsed(startTime), response(scene, new ModelCallResult("", 0, 0))))
                    .doOnError(exception -> logService.failure(requestContext.userId(), requestContext.ip(), scene,
                            request.questionId(), null, elapsed(startTime), errorMessage(toRuntimeException(exception))));
        } catch (RuntimeException exception) {
            logService.failure(requestContext.userId(), requestContext.ip(), scene,
                    request.questionId(), null, elapsed(startTime), errorMessage(exception));
            throw exception;
        }
    }

    private void prepare(AiRequestContext requestContext) {
        // 公共请求门禁集中在这里，保证解释、提示、分析三个场景使用同一套策略。
        if (!properties.isEnabled() || !properties.isUserEnabled()) {
            throw new AiException("AI assistant is disabled");
        }
        if (!StringUtils.hasText(requestContext.authorization())) {
            throw new AiException("Authorization header is required");
        }
        rateLimitService.check(requestContext.userId(), requestContext.ip());
    }

    private void prepareAdmin(AiRequestContext requestContext, String userIdentity) {
        if (!properties.isEnabled() || !properties.isAdminEnabled()) {
            throw new AiException("AI admin assistant is disabled");
        }
        if (!ADMIN_IDENTITY.equals(userIdentity)) {
            throw new AiException("AI admin assistant requires administrator permission");
        }
        if (!StringUtils.hasText(requestContext.authorization())) {
            throw new AiException("Authorization header is required");
        }
        rateLimitService.check(requestContext.userId(), requestContext.ip());
    }

    private ModelCallResult callModel(String userPrompt) {
        return callModel(promptService.systemPrompt(), userPrompt);
    }

    private ModelCallResult callModel(String systemPrompt, String userPrompt) {
        // Spring AI ChatClient 在这里真正调用 DeepSeek。
        ChatResponse chatResponse = chatClient.prompt()
                .system(systemPrompt)
                .user(userPrompt)
                .call()
                .chatResponse();
        if (chatResponse == null || chatResponse.getResult() == null || chatResponse.getResult().getOutput() == null) {
            throw new AiException("AI response is empty");
        }
        String answer = chatResponse.getResult().getOutput().getText();
        if (answer == null) {
            answer = "";
        }
        Usage usage = chatResponse.getMetadata() == null ? null : chatResponse.getMetadata().getUsage();
        return new ModelCallResult(answer, tokenCount(usage == null ? null : usage.getPromptTokens()),
                tokenCount(usage == null ? null : usage.getCompletionTokens()));
    }

    private Flux<String> streamModel(String systemPrompt, String userPrompt) {
        return chatClient.prompt()
                .system(systemPrompt)
                .user(userPrompt)
                .stream()
                .content();
    }

    private String enhancePrompt(String title, String content, String prompt) {
        String knowledge = knowledgeService.retrieve(title, content);
        if (!StringUtils.hasText(knowledge)) {
            return prompt;
        }
        return prompt + "\n\n" + knowledge;
    }

    private AiResponse response(AiScene scene, ModelCallResult result) {
        return new AiResponse(scene.name(), result.answer(), properties.getModel(),
                result.promptTokens(), result.completionTokens(), null);
    }

    private AiResponse withRequestId(AiResponse response, Long requestId) {
        return new AiResponse(response.scene(), response.answer(), response.model(),
                response.promptTokens(), response.completionTokens(), requestId);
    }

    private long elapsed(long startTime) {
        return System.currentTimeMillis() - startTime;
    }

    private String errorMessage(RuntimeException exception) {
        if (StringUtils.hasText(exception.getMessage())) {
            return exception.getMessage();
        }
        return exception.getClass().getSimpleName();
    }

    private void validateSubmissionOwner(Long userId, SubmissionContext context) {
        // 双重防护：oj-friend 已按用户过滤，这里再校验一次，避免上下文接口误用。
        if (context.userId() == null || !context.userId().equals(userId)) {
            throw new AiException("Submission does not belong to current user");
        }
    }

    private void validateExamScene(Long examId) {
        // 考试场景默认禁用用户端 AI，即使前端按钮被绕过，后端也要兜底拒绝。
        if (examId != null && !properties.isExamEnabled()) {
            throw new AiException("AI assistant is disabled in exam scenarios");
        }
    }

    private void validateCodeLength(String code) {
        if (StringUtils.hasText(code) && code.length() > properties.getMaxInputCodeLength()) {
            throw new AiException("Submitted code is too long for AI analysis");
        }
    }

    private int tokenCount(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    private RuntimeException toRuntimeException(Throwable throwable) {
        if (throwable instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new AiException(throwable.getMessage());
    }

    private record ModelCallResult(String answer, Integer promptTokens, Integer completionTokens) {
    }
}
