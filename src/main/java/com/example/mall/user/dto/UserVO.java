package com.example.mall.user.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 出参 VO（View Object）—— 对外暴露的用户视图
 *
 * 为什么不直接返回 Entity？
 *   User 里有 password。Entity 在 Service/Mapper 层内部流转（必须带密码才能落库），
 *   但响应给前端的对象绝不能带 —— 所以出口处换成 VO，字段白名单化。
 *   ≈ NestJS 里 entity 和 response 序列化时用 @Exclude() 隐藏密码，
 *   Java 这边更直接：单独建一个「视图类」，字段一目了然。
 */
@Data
public class UserVO {

    private Long id;

    private String username;

    private String nickname;

    private String avatar;

    private LocalDateTime createdAt;
}
