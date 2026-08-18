package com.example.mall.user.dto;

import lombok.Builder;
import lombok.Data;

/** 登录/刷新的返回体：token + 用户信息一起给（前端免二次请求） */
@Data
@Builder
public class TokenVO {

    private String accessToken;

    private String refreshToken;

    /** access token 剩余秒数，前端据此定时刷新 */
    private Long expiresIn;

    private UserVO user;
}
