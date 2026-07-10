package com.bite.ai.service;

import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiResponse;

public interface AiRequestLogService {

    void success(Long userId, String ip, AiScene scene, Long questionId, Long submissionId, AiResponse response);
}
