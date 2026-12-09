package com.somtop.common.api;

public enum ErrorCode {
    OK(0, "ok"),
    BAD_REQUEST(40001, "参数错误"),
    UNAUTHORIZED(40101, "未登录或登录已过期"),
    FORBIDDEN(40301, "无权限"),
    AGREEMENT_REQUIRED(40302, "请先签署协议"),
    NOT_FOUND(40401, "资源不存在"),
    IDEMPOTENT_CONFLICT(40901, "请求正在处理中"),
    BUSINESS_ERROR(42201, "业务校验失败"),
    RATE_LIMITED(42901, "请求过于频繁"),
    SYSTEM_ERROR(50001, "系统异常"),
    FEATURE_OFFLINE(50301, "功能未上线");

    private final int code;
    private final String message;
    ErrorCode(int code, String message) { this.code = code; this.message = message; }
    public int code() { return code; }
    public String message() { return message; }
}
