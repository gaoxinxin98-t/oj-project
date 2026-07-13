package com.bite.ai.client;

import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.context.QuestionContext;
import com.bite.ai.domain.context.SubmissionContext;
import com.bite.ai.domain.vo.ApiResponse;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class RestFriendContextClient implements FriendContextClient {

    private final RestClient restClient;

    private final AiProperties properties;

    public RestFriendContextClient(RestClient restClient, AiProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public QuestionContext getQuestionContext(AiRequestContext requestContext, Long questionId) {
        // AI 服务不直接查业务表，统一通过 oj-friend 获取已控制字段范围的上下文。
        ApiResponse<QuestionContext> response = restClient.get()
                .uri(properties.getContext().getFriendBaseUrl() + "/internal/ai/question-context?questionId={questionId}", questionId)
                // 透传用户身份和内部 token，oj-friend 会同时校验登录态和服务间权限。
                .header("Authorization", requestContext.authorization())
                .header("X-User-Id", String.valueOf(requestContext.userId()))
                .header("X-Internal-Token", properties.getContext().getInternalToken())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        return requireData(response);
    }

    @Override
    public SubmissionContext getSubmissionContext(AiRequestContext requestContext, Long questionId, Long submissionId) {
        // 透传原始用户 token，让 oj-friend 复用现有登录态和提交归属校验。
        ApiResponse<SubmissionContext> response = restClient.get()
                .uri(properties.getContext().getFriendBaseUrl()
                        + "/internal/ai/submission-context?questionId={questionId}&submissionId={submissionId}",
                        questionId, submissionId)
                // 提交上下文更敏感，必须让 oj-friend 按当前用户重新查库。
                .header("Authorization", requestContext.authorization())
                .header("X-User-Id", String.valueOf(requestContext.userId()))
                .header("X-Internal-Token", properties.getContext().getInternalToken())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        return requireData(response);
    }

    private static <T> T requireData(ApiResponse<T> response) {
        // 统一检查内部服务响应，避免后续业务逻辑处理空上下文。
        if (response == null || response.data() == null) {
            throw new IllegalStateException("Context service returned empty data");
        }
        if (response.code() != ApiResponse.SUCCESS_CODE) {
            throw new IllegalStateException("Context service returned code " + response.code());
        }
        return response.data();
    }
}
