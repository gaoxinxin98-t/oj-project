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
        ApiResponse<QuestionContext> response = restClient.get()
                .uri(properties.getContext().getFriendBaseUrl() + "/internal/ai/question-context?questionId={questionId}", questionId)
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
        ApiResponse<SubmissionContext> response = restClient.get()
                .uri(properties.getContext().getFriendBaseUrl()
                        + "/internal/ai/submission-context?questionId={questionId}&submissionId={submissionId}",
                        questionId, submissionId)
                .header("Authorization", requestContext.authorization())
                .header("X-User-Id", String.valueOf(requestContext.userId()))
                .header("X-Internal-Token", properties.getContext().getInternalToken())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        return requireData(response);
    }

    private static <T> T requireData(ApiResponse<T> response) {
        if (response == null || response.data() == null) {
            throw new IllegalStateException("Context service returned empty data");
        }
        if (response.code() != ApiResponse.SUCCESS_CODE) {
            throw new IllegalStateException("Context service returned code " + response.code());
        }
        return response.data();
    }
}
