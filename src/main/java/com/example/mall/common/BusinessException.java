package com.example.mall.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务异常 ≈ NestJS 里 throw new NotFoundException('用户不存在')
 *
 * 三个字段的分工：
 *   status  HTTP 状态码（404/400/403...）—— 决定 HTTP 层面返回什么
 *   code    业务错误码 —— 比 HTTP 更细，前端按它精确提示（如 40401=用户不存在）
 *   message 人类可读的报错信息
 *
 * 为什么不像 NestJS 一样按异常类型分（NotFoundException/BadRequestException）？
 * Java 里「一类异常一个类」会爆炸，国内实践是一个 BusinessException 承载所有
 * 业务错误，靠 code 区分 —— 简单直接。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final int code;

    /** 最常用：HTTP 400 + 业务码 400（通用客户端错误） */
    public BusinessException(String message) {
        this(HttpStatus.BAD_REQUEST, 400, message);
    }

    public BusinessException(HttpStatus status, int code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
