package com.example.mall.security;

/**
 * 当前登录用户 ≈ NestJS 里 validate() 返回后挂在 request.user 上的对象
 *
 * record：Java 14+ 的不可变数据类，一行声明自动生成构造器/getter/equals ——
 * 是 Java 里最接近 TypeScript interface + type 的东西
 */
public record LoginUser(Long userId, String username) {
}
