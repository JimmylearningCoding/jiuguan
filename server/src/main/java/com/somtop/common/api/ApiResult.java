package com.somtop.common.api;

import org.slf4j.MDC;

public record ApiResult<T>(int code, String message, T data, String requestId) {
    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(0, "ok", data, MDC.get("traceId"));
    }
    public static <T> ApiResult<T> fail(int code, String message) {
        return new ApiResult<>(code, message, null, MDC.get("traceId"));
    }
}
