package com.example.course.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.io.Serializable;

/**
 * 统一返回格式：{@code { code, message, data }}。
 *
 * <p>出错时额外带一个 {@code traceId}（成功响应不带，避免每条响应都多一个无意义字段）：
 * 用户报「刚才报错了」，凭这个编号就能在日志里捞出整条请求链路。
 */
public class Result<T> implements Serializable {

    private int code;
    private String message;
    private T data;

    /** 仅错误响应填充；为 null 时不会出现在 JSON 里 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String traceId;

    public Result() {
    }

    private Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(ResultCode.SUCCESS.getCode(), ResultCode.SUCCESS.getMessage(), data);
    }

    public static <T> Result<T> fail(ResultCode resultCode) {
        return fail(resultCode.getCode(), resultCode.getMessage());
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
