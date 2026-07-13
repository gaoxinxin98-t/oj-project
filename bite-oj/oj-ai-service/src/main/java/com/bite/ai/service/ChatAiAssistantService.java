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
            String answer = callModel(promptService.buildQuestionExplainPrompt(context));
            AiResponse response = response(scene, answer);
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
            String answer = callModel(promptService.buildQuestionHintPrompt(context, request.level()));
            AiResponse response = response(scene, answer);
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
            String answer = callModel(promptService.buildSubmissionAnalyzePrompt(questionContext, submissionContext));
            AiResponse response = response(scene, answer);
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

    private String callModel(String userPrompt) {
        // Spring AI ChatClient 在这里真正调用 DeepSeek。
        return chatClient.prompt()
                .system(promptService.systemPrompt())
                .user(userPrompt)
                .call()
                .content();
    }

    private AiResponse response(AiScene scene, String answer) {
        return new AiResponse(scene.name(), answer, properties.getModel(), 0, 0, null);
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
}
