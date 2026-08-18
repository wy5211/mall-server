package com.example.mall.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis 配置 ≈ NestJS 里给 Redis module 提供客户端实例
 *
 * Spring 默认的 RedisTemplate 用 JDK 二进制序列化（存进去乱码不可读），
 * 标准姿势：key 用 String、value 用 JSON —— 缓存内容在 redis-cli 里肉眼可读，调试友好
 */
@Configuration
public class RedisConfig {

    /** 手动操作 Redis 用（限流计数、在线状态等） */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(jsonSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(jsonSerializer());
        template.afterPropertiesSet();
        return template;
    }

    /** @Cacheable 的存储配置：key 前缀自动 = 缓存名，TTL 10 分钟 */
    @Bean
    public CacheManager cacheManager(RedisConnectionFactory factory) {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(jsonSerializer()))
                .computePrefixWith(name -> "im:cache:" + name + ":");
        return RedisCacheManager.builder(factory).cacheDefaults(config).build();
    }

    /**
     * JSON 序列化（带类型信息，反序列化能还原原始类）
     *
     * ⚠️ 两个必踩的坑（真实调试出来的）：
     *   1. 默认 ObjectMapper 不认识 LocalDateTime —— 必须注册 JavaTimeModule，
     *      否则 @Cacheable 缓存带时间字段的 VO 时直接 500
     *   2. 裸 new 的 ObjectMapper 没继承 Spring MVC 的任何定制 —— HTTP 层和缓存层
     *      的 JSON 规则要各自配齐，这是和 NestJS（全局 pipe/serializer 一把梭）的差异
     */
    private GenericJackson2JsonRedisSerializer jsonSerializer() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());                       // 支持 LocalDateTime
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);    // ISO-8601 可读格式
        mapper.activateDefaultTyping(
                com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY);
        return new GenericJackson2JsonRedisSerializer(mapper);
    }
}
