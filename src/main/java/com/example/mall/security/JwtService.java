package com.example.mall.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 签发与解析 ≈ @nestjs/jwt 的 JwtService（sign / verify / decode）
 *
 * Payload 结构 ≈ NestJS 的 sign({ sub, username, type })：
 *   sub      用户 id（JWT 标准字段）
 *   username 用户名
 *   type     access | refresh —— 一个签名密钥区分两种 token
 *
 * 过期/篡改会抛 JwtException 子类，由 JwtAuthFilter 捕获 —— 同 jsonwebtoken 的 TokenExpiredError
 */
@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties props;

    private SecretKey key() {
        // hmacShaKeyFor 会校验密钥长度（HS256 需 >= 256bit），太短直接启动报错 —— 安全兜底
        return Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(Long userId, String username) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("type", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + props.getAccessTtlMinutes() * 60_000))
                .signWith(key())
                .compact();
    }

    public String generateRefreshToken(Long userId) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", "refresh")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + props.getRefreshTtlDays() * 86_400_000L))
                .signWith(key())
                .compact();
    }

    /** 解析并校验签名/有效期，失败抛 JwtException ≈ jwt.verify 的 TokenExpiredError/JsonWebTokenError */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key()).build().parseSignedClaims(token).getPayload();
    }
}
