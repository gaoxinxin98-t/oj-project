package com.bite.ai.service;

import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class Slf4jAiRequestLogService implements AiRequestLogService {

    private static final Logger log = LoggerFactory.getLogger(Slf4jAiRequestLogService.class);

    @Override
    public void success(Long userId, String ip, AiScene scene, Long questionId, Long submissionId, AiResponse response) {
        log.info("ai request success userId={} ip={} scene={} questionId={} submissionId={} model={}",
                userId, ip, scene, questionId, submissionId, response.model());
    }
}
