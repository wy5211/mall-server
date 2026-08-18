package com.example.mall.order;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 趋势递增订单号：20260818153045 + 000123（Redis INCR 按天自增）
 *
 * 为什么不用自增 id 当订单号？
 *   1. 竞品爬你的订单号就能估算日单量（id 今天比昨天大多少 = 今天单量）
 *   2. 分库分表后各自自增会撞号（趋势递增方案天然可扩展：加机器位）
 * 雪花算法（Snowflake）是工业版：时间戳+机器位+序列号 —— 结构同理，这里用最简可读版教学
 *
 * Redis 挂了怎么办？INCR 抛异常时降级时间戳+随机数（仍有极小概率撞，由 uk_order_no 兜底）
 */
@Component
@RequiredArgsConstructor
public class OrderNoGenerator {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final StringRedisTemplate redisTemplate;

    public String next() {
        String prefix = LocalDateTime.now().format(DATE_TIME);
        try {
            String counterKey = "mall:order:no:" + prefix.substring(0, 8);   // 按天滚动 key
            Long seq = redisTemplate.opsForValue().increment(counterKey);
            redisTemplate.expire(counterKey, java.time.Duration.ofDays(2));
            return prefix + String.format("%06d", seq);
        } catch (Exception e) {
            // Redis 不可用降级：毫秒+随机，足够散列，撞号由唯一索引兜底
            return prefix + String.format("%06d", System.nanoTime() % 1_000_000);
        }
    }
}
