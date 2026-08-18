package com.example.mall.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 类型安全配置 ≈ 自定义 config namespace：
 *   registerAs('jwt', () => process.env) 之后 jwt.secret / jwt.expiresIn
 *
 * Spring 会把 application.yml 里 jwt.* 前缀的字段自动绑定到同类名字段
 * （kebab-case 的 access-ttl-minutes -> accessTtlMinutes，同 map-underscore 驼峰转换）
 */
@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** HS256 签名密钥 */
    private String secret;

    /** access token 有效期（分钟） */
    private long accessTtlMinutes = 120;

    /** refresh token 有效期（天） */
    private long refreshTtlDays = 14;
}
