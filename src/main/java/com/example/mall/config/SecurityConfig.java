package com.example.mall.config;

import com.example.mall.security.JwtAuthFilter;
import com.example.mall.security.RestAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 主配置 ≈ AppModule 里一次性的全局装配：
 *
 *   APP_GUARD = JwtAuthGuard（全局鉴权）
 *   + @Public() 装饰器白名单
 *
 * Java 的写法是链式 DSL（lambda 风格）。别被行数吓到，结构就四件事：
 *   1. 关 CSRF（无 Cookie 会话，纯 token 无此风险）
 *   2. 无状态会话（不建 HttpSession，每次请求独立）
 *   3. 路由级授权规则（白名单 vs 其余全部登录）
 *   4. 把 JwtAuthFilter 插进过滤器链
 *
 * ⚠️ 第一道坎预警：一旦引入 spring-boot-starter-security，
 * 所有接口默认 401 —— 安全默认开启，放行要显式声明（Nest 是默认放行，正好相反）
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final RestAuthenticationEntryPoint entryPoint;

    @Bean
    public PasswordEncoder passwordEncoder() {
        // ≈ bcrypt 包（Nest 里也常用 bcrypt.hash/compare），强度 10 轮
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // ≈ @Public() 白名单：注册/登录、健康检查、Swagger
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/refresh",
                                "/api/health", "/api/payments/callback",
                                "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        // 电商惯例：逛商品免登录，交易（购物车/下单/支付）才要登录
                        // 与 IM 的差异：IM 所有接口都登录；mall 按 HTTP 方法细分放行
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/products/**", "/api/seckill/activities/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
