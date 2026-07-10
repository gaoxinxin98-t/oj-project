package com.bite.ai.service;

import com.bite.ai.config.AiProperties;
import com.bite.ai.exception.AiRateLimitException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class RedisRateLimitService implements RateLimitService {

    private static final DateTimeFormatter MINUTE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final StringRedisTemplate redisTemplate;

    private final AiProperties properties;

    public RedisRateLimitService(StringRedisTemplate redisTemplate, AiProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Override
    public void check(Long userId, String ip) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        String minute = LocalDateTime.now().format(MINUTE_FORMATTER);
        checkKey("ai:limit:user:" + userId + ":" + minute, properties.getRateLimit().getUserPerMinute());
        if (StringUtils.hasText(ip)) {
            checkKey("ai:limit:ip:" + ip + ":" + minute, properties.getRateLimit().getIpPerMinute());
        }
    }

    private void checkKey(String key, int limit) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofMinutes(2));
        }
        if (count != null && count > limit) {
            throw new AiRateLimitException("AI assistant is called too frequently, please try again later");
        }
    }
}
