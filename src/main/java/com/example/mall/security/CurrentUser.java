package com.example.mall.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自定义参数注解 ≈ NestJS 的自定义 param 装饰器：
 *
 *   export const CurrentUser = createParamDecorator((data, req) => req.user);
 *   @Get('me') me(@CurrentUser() user: LoginUser) {}
 *
 * 用法：@GetMapping("/me") me(@CurrentUser LoginUser user) {}
 * 由 CurrentUserArgumentResolver 负责真正取值
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUser {
}
