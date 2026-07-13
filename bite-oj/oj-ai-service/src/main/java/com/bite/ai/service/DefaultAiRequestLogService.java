package com.bite.ai.service;

import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.dto.AiLogQueryRequest;
import com.bite.ai.domain.enums.AiScene;
import com.bite.ai.domain.vo.AiLogPageResponse;
import com.bite.ai.domain.vo.AiLogRecord;
import com.bite.ai.domain.vo.AiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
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

    private static final int DEFAULT_PAGE_NUM = 1;

    private static final int DEFAULT_PAGE_SIZE = 10;

    private static final int MAX_PAGE_SIZE = 100;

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

    @Override
    public AiLogPageResponse page(AiLogQueryRequest request) {
        AiProperties.Jdbc jdbc = properties.getLog().getJdbc();
        if (!jdbc.isEnabled() || !StringUtils.hasText(jdbc.getUrl())) {
            return new AiLogPageResponse(0L, List.of());
        }

        QueryParts queryParts = buildQueryParts(request);
        int pageNum = pageNum(request);
        int pageSize = pageSize(request);
        int offset = (pageNum - 1) * pageSize;

        String countSql = "SELECT COUNT(1) FROM ai_request_log " + queryParts.whereSql();
        String listSql = """
                SELECT id, user_id, ip, scene, question_id, submission_id, provider, model_name,
                       prompt_tokens, completion_tokens, total_tokens, status, error_message,
                       latency_ms, created_time
                FROM ai_request_log
                %s
                ORDER BY created_time DESC
                LIMIT ? OFFSET ?
                """.formatted(queryParts.whereSql());

        try {
            Class.forName(jdbc.getDriverClassName());
            try (Connection connection = DriverManager.getConnection(jdbc.getUrl(), jdbc.getUsername(), jdbc.getPassword())) {
                long total = queryTotal(connection, countSql, queryParts.params());
                List<AiLogRecord> rows = queryRows(connection, listSql, queryParts.params(), pageSize, offset);
                return new AiLogPageResponse(total, rows);
            }
        } catch (Exception exception) {
            log.warn("failed to query ai request log", exception);
            return new AiLogPageResponse(0L, List.of());
        }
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

    private QueryParts buildQueryParts(AiLogQueryRequest request) {
        if (request == null) {
            return new QueryParts("", List.of());
        }
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (request.userId() != null) {
            conditions.add("user_id = ?");
            params.add(request.userId());
        }
        if (request.questionId() != null) {
            conditions.add("question_id = ?");
            params.add(request.questionId());
        }
        if (StringUtils.hasText(request.scene())) {
            conditions.add("scene = ?");
            params.add(request.scene().trim());
        }
        if (StringUtils.hasText(request.status())) {
            conditions.add("status = ?");
            params.add(request.status().trim());
        }
        LocalDateTime startTime = parseTime(request.startTime());
        if (startTime != null) {
            conditions.add("created_time >= ?");
            params.add(Timestamp.valueOf(startTime));
        }
        LocalDateTime endTime = parseTime(request.endTime());
        if (endTime != null) {
            conditions.add("created_time <= ?");
            params.add(Timestamp.valueOf(endTime));
        }
        String whereSql = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
        return new QueryParts(whereSql, params);
    }

    private long queryTotal(Connection connection, String sql, List<Object> params) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong(1);
                }
            }
        }
        return 0L;
    }

    private List<AiLogRecord> queryRows(Connection connection, String sql, List<Object> params,
                                        int pageSize, int offset) throws Exception {
        List<AiLogRecord> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            statement.setInt(params.size() + 1, pageSize);
            statement.setInt(params.size() + 2, offset);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    Timestamp createdTime = resultSet.getTimestamp("created_time");
                    rows.add(new AiLogRecord(
                            resultSet.getLong("id"),
                            resultSet.getLong("user_id"),
                            resultSet.getString("ip"),
                            resultSet.getString("scene"),
                            getLong(resultSet, "question_id"),
                            getLong(resultSet, "submission_id"),
                            resultSet.getString("provider"),
                            resultSet.getString("model_name"),
                            resultSet.getInt("prompt_tokens"),
                            resultSet.getInt("completion_tokens"),
                            resultSet.getInt("total_tokens"),
                            resultSet.getString("status"),
                            resultSet.getString("error_message"),
                            resultSet.getLong("latency_ms"),
                            createdTime == null ? null : createdTime.toLocalDateTime()));
                }
            }
        }
        return rows;
    }

    private void bindParams(PreparedStatement statement, List<Object> params) throws Exception {
        for (int index = 0; index < params.size(); index++) {
            statement.setObject(index + 1, params.get(index));
        }
    }

    private Long getLong(ResultSet resultSet, String column) throws Exception {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime parseTime(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim().replace(" ", "T"));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private int pageNum(AiLogQueryRequest request) {
        if (request == null || request.pageNum() == null || request.pageNum() < 1) {
            return DEFAULT_PAGE_NUM;
        }
        return request.pageNum();
    }

    private int pageSize(AiLogQueryRequest request) {
        if (request == null || request.pageSize() == null || request.pageSize() < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(request.pageSize(), MAX_PAGE_SIZE);
    }

    private record QueryParts(String whereSql, List<Object> params) {
    }
}
