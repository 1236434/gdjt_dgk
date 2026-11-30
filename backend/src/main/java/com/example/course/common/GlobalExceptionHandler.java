package com.example.course.common;

import com.example.course.support.TraceIdFilter;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException e) {
        return ResponseEntity.status(statusOf(e.getCode()))
                .body(fail(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse(ResultCode.BAD_REQUEST.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(fail(ResultCode.BAD_REQUEST.getCode(), message));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<Void>> handleConstraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .findFirst()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .orElse(ResultCode.BAD_REQUEST.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(fail(ResultCode.BAD_REQUEST.getCode(), message));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Result<Void>> handleBadRequest(Exception e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(fail(ResultCode.BAD_REQUEST.getCode(), e.getMessage()));
    }

    /**
     * 上传文件超过 spring.servlet.multipart.max-file-size 时给出可读提示，
     * 否则会落到 500，前端只看到「服务器内部错误」。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(fail(ResultCode.BAD_REQUEST.getCode(), "上传文件过大，请拆分后再导入"));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(fail(ResultCode.CONFLICT.getCode(), "数据已存在或发生并发冲突"));
    }

    /**
     * 请求的路径没有对应的接口。
     *
     * <p>不单独处理会落到下面的 {@code Exception} 兜底，把「地址写错了」报成 500，
     * 既误导排查方向，也会让监控把前端拼错 URL 当成服务端故障告警。
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<Result<Void>> handleNotFound(Exception e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(fail(ResultCode.NOT_FOUND.getCode(), "接口不存在：" + requestPath(e)));
    }

    /**
     * 路径存在但不支持该方法（例如对 PATCH 接口发 GET）。
     *
     * <p>同样不能落到 500 兜底：这是调用方用错了方法，不是服务端故障。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(fail(HttpStatus.METHOD_NOT_ALLOWED.value(),
                        "该接口不支持 " + e.getMethod() + " 请求"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("未处理的异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(fail(ResultCode.INTERNAL_ERROR.getCode(), ResultCode.INTERNAL_ERROR.getMessage()));
    }

    /**
     * 统一构造错误响应并带上 traceId。
     *
     * <p>所有错误响应都带：用户报了编号，就能查到当时的入参与账号，
     * 比只报一句「保存失败」有用得多。
     */
    private Result<Void> fail(int code, String message) {
        Result<Void> result = Result.fail(code, message);
        result.setTraceId(TraceIdFilter.current());
        return result;
    }

    private HttpStatus statusOf(int code) {
        try {
            return HttpStatus.valueOf(code);
        } catch (IllegalArgumentException ignored) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }

    /** 从「找不到接口」的异常里取出请求路径，方便前端一眼看出是不是 URL 拼错了 */
    private String requestPath(Exception e) {
        if (e instanceof NoResourceFoundException notFound) {
            return notFound.getResourcePath();
        }
        if (e instanceof NoHandlerFoundException notFound) {
            return notFound.getRequestURL();
        }
        return "";
    }
}
