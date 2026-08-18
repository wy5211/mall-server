package com.example.mall.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解 ≈ NestJS 里用 @UseInterceptors(RateLimitInterceptor) + 自定义装饰器传参
 *
 * 用法：@RateLimit(key = "send-msg", limit = 5, windowSeconds = 1)
 * 语义：同一用户 windowSeconds 秒内最多 limit 次，超出返回 429
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 业务键（拼进 Redis key，区分不同接口） */
    String key();

    /** 窗口内最大次数 */
    int limit() default 5;

    /** 窗口长度（秒） */
    int windowSeconds() default 1;
}
