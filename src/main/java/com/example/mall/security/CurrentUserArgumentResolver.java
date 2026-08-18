package com.example.mall.security;

import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * @CurrentUser 注解的取值逻辑（Nest 的 createParamDecorator 回调干的事）
 * Controller 方法参数上见到 @CurrentUser LoginUser，就从这个方法里返回当前登录者
 *
 * ⚠️ @Component 不能忘：忘了它就不是 Bean，WebMvcConfig 构造器注入直接炸 ——
 * 这个 Bug 真实发生过（集成测试抓出来的），忘了注解 = 没进容器，经典新手坑
 */
@Component
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                && parameter.getParameterType().equals(LoginUser.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;   // 理论到不了这里：路由已被 JwtAuthFilter + 授权规则保护
    }
}
