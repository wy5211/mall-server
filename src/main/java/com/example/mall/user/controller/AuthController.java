package com.example.mall.user.controller;

import com.example.mall.common.Result;
import com.example.mall.user.dto.LoginDTO;
import com.example.mall.user.dto.TokenVO;
import com.example.mall.user.dto.UserCreateDTO;
import com.example.mall.security.LoginUser;
import com.example.mall.security.CurrentUser;
import com.example.mall.user.service.AuthService;
import com.example.mall.user.dto.UserVO;
import com.example.mall.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ≈ NestJS 的 AuthController + @Public() 装饰的白名单路由
 * （路径白名单在 SecurityConfig 里声明过了）
 */
@Tag(name = "Auth", description = "认证模块")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;

    @Operation(summary = "注册")
    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody UserCreateDTO dto) {
        return Result.ok(authService.register(dto));
    }

    @Operation(summary = "登录")
    @PostMapping("/login")
    public Result<TokenVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.ok(authService.login(dto));
    }

    @Operation(summary = "刷新 token")
    @PostMapping("/refresh")
    public Result<TokenVO> refresh(@Valid @RequestBody RefreshDTO dto) {
        return Result.ok(authService.refresh(dto.getRefreshToken()));
    }

    /** 演示 @CurrentUser 用法 ≈ @Get('me') me(@CurrentUser() user) */
    @Operation(summary = "当前登录用户信息")
    @GetMapping("/me")
    public Result<UserVO> me(@CurrentUser LoginUser user) {
        return Result.ok(userService.getById(user.userId()));
    }

    /** 内部 DTO：文件里唯一 public 类是 Controller，这个小 DTO 只被本类用 —— Java 允许同文件多个非 public 类 */
    @Data
    public static class RefreshDTO {
        @NotBlank(message = "refreshToken 不能为空")
        private String refreshToken;
    }
}
