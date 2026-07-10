package com.bite.ai.domain.vo;

public record ApiResponse<T>(
        int code,
        String msg,
        T data
) {

    public static final int SUCCESS_CODE = 1000;

    public static final int FAILED_CODE = 3000;

    public static final int FREQUENT_CODE = 3106;

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(SUCCESS_CODE, "success", data);
    }

    public static <T> ApiResponse<T> fail(String msg) {
        return new ApiResponse<>(FAILED_CODE, msg, null);
    }
}
