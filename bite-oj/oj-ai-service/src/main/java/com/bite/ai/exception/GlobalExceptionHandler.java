package com.bite.ai.exception;

import com.bite.ai.domain.vo.ApiResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AiRateLimitException.class)
    public ApiResponse<Void> handleRateLimit(AiRateLimitException exception) {
        return new ApiResponse<>(ApiResponse.FREQUENT_CODE, exception.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResponse<Void> handleValidation(MethodArgumentNotValidException exception) {
        return ApiResponse.fail("Invalid request");
    }

    @ExceptionHandler(AiException.class)
    public ApiResponse<Void> handleAiException(AiException exception) {
        return ApiResponse.fail(exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleException(Exception exception) {
        return ApiResponse.fail("AI service is unavailable");
    }
}
