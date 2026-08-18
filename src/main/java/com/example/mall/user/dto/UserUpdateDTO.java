package com.example.mall.user.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新 DTO：字段可空 = 不更新该字段（partial update 语义，同 Prisma）
 * 不提供 username/password —— 改密走专门的接口（Phase 2 之后的事）
 */
@Data
public class UserUpdateDTO {

    @Size(min = 1, max = 64, message = "nickname 最长 64 个字符")
    private String nickname;

    @Size(max = 255, message = "avatar URL 过长")
    private String avatar;
}
