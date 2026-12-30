package com.jianzhang.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
final class ApiExceptionHandler extends ResponseEntityExceptionHandler {
  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    if (status.is5xxServerError()) {
      return serverError(ex);
    }
    ApiError error =
        switch (status.value()) {
          case 400 -> new ApiError("INVALID_REQUEST", "请检查请求参数和格式");
          case 404 -> new ApiError("NOT_FOUND", "请求的资源不存在");
          case 405 -> new ApiError("METHOD_NOT_ALLOWED", "请求方法不支持");
          case 415 -> new ApiError("UNSUPPORTED_MEDIA_TYPE", "请求内容类型不支持");
          default -> new ApiError("REQUEST_FAILED", "请求失败");
        };
    return new ResponseEntity<>(error, headers, status);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> serverError(Exception ex) {
    LOG.error("请求处理失败，异常类型为 {}", ex.getClass().getName());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(new ApiError("INTERNAL_ERROR", "系统异常，请稍后重试"));
  }
}
