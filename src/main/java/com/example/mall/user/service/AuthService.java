package com.example.mall.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.common.BusinessException;
import com.example.mall.user.dto.LoginDTO;
import com.example.mall.user.dto.TokenVO;
import com.example.mall.user.dto.UserCreateDTO;
import com.example.mall.user.dto.UserVO;
import com.example.mall.user.entity.User;
import com.example.mall.user.mapper.UserMapper;
import com.example.mall.security.JwtProperties;
import com.example.mall.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 认证业务 ≈ auth.service.ts（NestJS 的 AuthService：validateUser / login）
 *
 * 双 token 机制（和你们前端 PC 端大概率同款）：
 *   access  短命，放请求头，管 API 访问
 *   refresh 长命，只用来换新 access（本教学版直接用 JWT 实现；
 *           生产常见做法是存 Redis 可主动吊销 —— 见 Phase 5 注释）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    /** 注册 ≈ authService.register：直接复用用户的创建逻辑 */
    public Long register(UserCreateDTO dto) {
        return userService.create(dto);
    }

    /** 登录：查用户 -> 比对密码 -> 发 token */
    public TokenVO login(LoginDTO dto) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername()));

        // 统一报「用户名或密码错误」：不区分哪个错 —— 防止撞库探测有效用户名（安全惯例）
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, 40101, "用户名或密码错误");
        }

        UserVO userVO = userService.getById(user.getId());
        return issueTokens(user, userVO);
    }

    /** 刷新：验 refresh token（签名+有效期+类型）-> 换新 access（顺带轮换 refresh） */
    public TokenVO refresh(String refreshToken) {
        try {
            Claims claims = jwtService.parse(refreshToken);
            if (!"refresh".equals(claims.get("type"))) {
                throw new BusinessException("该 token 不是 refresh token");
            }
            Long userId = Long.valueOf(claims.getSubject());
            User user = userMapper.selectById(userId);
            if (user == null) {
                throw new BusinessException(HttpStatus.UNAUTHORIZED, 40101, "用户不存在");
            }
            return issueTokens(user, userService.getById(userId));
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, 40102, "refresh token 无效或已过期");
        }
    }

    private TokenVO issueTokens(User user, UserVO userVO) {
        return TokenVO.builder()
                .accessToken(jwtService.generateAccessToken(user.getId(), user.getUsername()))
                .refreshToken(jwtService.generateRefreshToken(user.getId()))
                .expiresIn(jwtProperties.getAccessTtlMinutes() * 60)
                .user(userVO)
                .build();
    }
}
