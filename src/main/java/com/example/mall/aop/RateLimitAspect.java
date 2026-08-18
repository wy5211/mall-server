package com.example.mall.aop;

import com.example.mall.annotation.RateLimit;
import com.example.mall.common.BusinessException;
import com.example.mall.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 限流切面 —— AOP 的入门样板
 *
 * ≈ NestJS 的 Interceptor：方法调用前后插一层逻辑，不改业务代码。
 * Java 的实现方式是「动态代理 + 注解匹配」，Spring 帮你把切面织入，
 * 你只需要声明 @Aspect + 切点表达式。
 *
 * 算法：Redis 固定窗口计数（INCR + EXPIRE）
 *   - 简单直观，但窗口交界处可能放过 2 倍流量（边界突刺）
 *   - 生产级：滑动窗口（ZSET）或 Lua 脚本保证 INCR+EXPIRE 原子性
 *   - 教学版对这个量级完全够用，注释留坑给进阶
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private final StringRedisTemplate redisTemplate;

    /** @annotation(rateLimit)：凡是标了 @RateLimit 的方法都走这里 —— 切点表达式 */
    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        String identity = resolveIdentity();
        String redisKey = "im:rate:" + rateLimit.key() + ":" + identity;

        Long count = redisTemplate.opsForValue().increment(redisKey);
        if (count != null && count == 1) {
            redisTemplate.expire(redisKey, java.time.Duration.ofSeconds(rateLimit.windowSeconds()));
        }
        if (count != null && count > rateLimit.limit()) {
            log.warn("限流触发 key={} identity={} count={}", rateLimit.key(), identity, count);
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, 42901,
                    "操作太频繁，请稍后再试");
        }
        return joinPoint.proceed();   // 放行：真正执行目标方法
    }

    /** 限流主体：登录用户按 userId，未登录按 IP */
    private String resolveIdentity() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser loginUser) {
            return "u" + loginUser.userId();
        }
        var attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            String ip = attrs.getRequest().getHeader("X-Forwarded-For");
            if (ip == null || ip.isBlank()) {
                ip = attrs.getRequest().getRemoteAddr();
            }
            return "ip" + ip;
        }
        return "anonymous";
    }
}
