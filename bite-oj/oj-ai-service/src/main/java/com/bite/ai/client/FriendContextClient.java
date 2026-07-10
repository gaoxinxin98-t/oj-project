package com.bite.ai.client;

import com.bite.ai.domain.context.QuestionContext;
import com.bite.ai.domain.context.SubmissionContext;
import com.bite.ai.domain.context.AiRequestContext;

public interface FriendContextClient {

    QuestionContext getQuestionContext(AiRequestContext requestContext, Long questionId);

    SubmissionContext getSubmissionContext(AiRequestContext requestContext, Long questionId, Long submissionId);
}
