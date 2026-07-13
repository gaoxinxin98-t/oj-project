package com.bite.ai.service;

import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class DefaultAiRequestLogService implements AiRequestLogService {

    private static final Logger log = LoggerFactory.getLogger(DefaultAiRequestLogService.class);

    private static final String INSERT_SQL = """
            INSERT INTO ai_request_log
            (id, user_id, ip, scene, question_id, submission_id, provider, model_name,
             prompt_tokens, completion_tokens, total_tokens, status, error_message, latency_ms, created_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final int MAX_ERROR_MESSAGE_LENGTH = 512;

    private final AiProperties properties;

    private final AtomicLong lastId = new AtomicLong();

    public DefaultAiRequestLogService(AiProperties properties) {
        this.properties = properties;
    }

    @Override
    public Long success(Long userId, String ip, AiScene scene, Long questionId, Long submissionId,
                        long latencyMs, AiResponse response) {
        Long requestId = save(userId, ip, scene, questionId, submissionId, response.model(),
                response.promptTokens(), response.completionTokens(), "SUCCESS", null, latencyMs);
        log.info("ai request success requestId={} userId={} ip={} scene={} questionId={} submissionId={} model={} latencyMs={}",
                requestId, userId, ip, scene, questionId, submissionId, response.model(), latencyMs);
        return requestId;
    }

    @Override
    public Long failure(Long userId, String ip, AiScene scene, Long questionId, Long submissionId,
                        long latencyMs, String errorMessage) {
        Long requestId = save(userId, ip, scene, questionId, submissionId, properties.getModel(),
                0, 0, "FAILED", errorMessage, latencyMs);
        log.warn("ai request failed requestId={} userId={} ip={} scene={} questionId={} submissionId={} latencyMs={} error={}",
                requestId, userId, ip, scene, questionId, submissionId, latencyMs, errorMessage);
        return requestId;
    }

    private Long save(Long userId, String ip, AiScene scene, Long questionId, Long submissionId,
                      String model, Integer promptTokens, Integer completionTokens,
                      String status, String errorMessage, long latencyMs) {
        AiProperties.Jdbc jdbc = properties.getLog().getJdbc();
        // 日志落库可以按环境关闭；关闭时不影响 AI 正常返回。
        if (!jdbc.isEnabled() || !StringUtils.hasText(jdbc.getUrl())) {
            return null;
        }
        long requestId = nextId();
        try {
            Class.forName(jdbc.getDriverClassName());
            try (Connection connection = DriverManager.getConnection(jdbc.getUrl(), jdbc.getUsername(), jdbc.getPassword());
                 PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
                int promptTokenCount = tokenCount(promptTokens);
                int completionTokenCount = tokenCount(completionTokens);
                statement.setLong(1, requestId);
                statement.setObject(2, userId);
                statement.setString(3, ip);
                statement.setString(4, scene.name());
                statement.setObject(5, questionId);
                statement.setObject(6, submissionId);
                statement.setString(7, properties.getProvider());
                statement.setString(8, model);
                statement.setInt(9, promptTokenCount);
                statement.setInt(10, completionTokenCount);
                statement.setInt(11, promptTokenCount + completionTokenCount);
                statement.setString(12, status);
                statement.setString(13, truncate(errorMessage));
                statement.setLong(14, latencyMs);
                statement.setTimestamp(15, Timestamp.valueOf(LocalDateTime.now()));
                statement.executeUpdate();
            }
            return requestId;
        } catch (Exception exception) {
            // 日志写入失败不能影响用户侧 AI 调用，只保留服务端告警。
            log.warn("failed to write ai request log requestId={} status={}", requestId, status, exception);
            return null;
        }
    }

    private long nextId() {
        while (true) {
            long base = System.currentTimeMillis() << 20;
            long current = lastId.get();
            long next = Math.max(base, current + 1);
            if (lastId.compareAndSet(current, next)) {
                return next;
            }
        }
    }

    private int tokenCount(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    private String truncate(String value) {
        if (!StringUtils.hasText(value) || value.length() <= MAX_ERROR_MESSAGE_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_ERROR_MESSAGE_LENGTH);
    }
}
