package com.bite.ai.service;

public interface RateLimitService {

    void check(Long userId, String ip);
}
