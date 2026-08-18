package com.example.mall.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理 ≈ main.ts 里 app.useGlobalFilters(new AllExceptionsFilter())
 *
 * @RestControllerAdvice = 「拦截所有 @RestController 抛出的异常」的横切声明
 * @ExceptionHandler(X.class) ≈ @Catch(X) —— 声明这个方法处理哪类异常
 *
 * 执行顺序：Controller/Service 抛异常 → Spring 在这里找到匹配的 handler
 * → 返回统一 Result 形状，前端拿到的报错永远是 { code, message, data }。
 *
 * 对照 NestJS 的异常过滤器链，概念完全同构，只是 Java 用「一个类多个方法」
 * 而不是一个 Filter 类 catch 一切。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** DTO 校验失败 ≈ ValidationPipe 抛的 BadRequestException */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .findFirst()
                .orElse("参数校验失败");
        return ResponseEntity.badRequest().body(Result.error(400, message));
    }

    /** 业务异常 ≈ 自定义业务 Error（带 HTTP 状态语义） */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e) {
        return ResponseEntity.status(e.getStatus()).body(Result.error(e.getCode(), e.getMessage()));
    }

    /** 唯一索引冲突：username 重复注册时数据库抛出（uk_username 约束） */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Result.error(409, "资源已存在（用户名被占用）"));
    }

    /** 兜底 ≈ @Catch(Exception)：未知异常记日志（日志里有堆栈），对外不泄露细节 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnknown(Exception e) {
        log.error("未处理异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Result.error(500, "服务器内部错误"));
    }
}
