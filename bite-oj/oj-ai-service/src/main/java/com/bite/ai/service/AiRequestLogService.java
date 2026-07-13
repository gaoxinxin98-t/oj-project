package com.bite.ai.service;

import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.dto.AiLogQueryRequest;
import com.bite.ai.domain.vo.AiLogPageResponse;
import com.bite.ai.domain.vo.AiResponse;

public interface AiRequestLogService {

    Long success(Long userId, String ip, AiScene scene, Long questionId, Long submissionId,
                 long latencyMs, AiResponse response);

    Long failure(Long userId, String ip, AiScene scene, Long questionId, Long submissionId,
                 long latencyMs, String errorMessage);

    AiLogPageResponse page(AiLogQueryRequest request);
}
