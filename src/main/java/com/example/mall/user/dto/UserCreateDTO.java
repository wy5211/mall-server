package com.example.mall.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 入参 DTO ≈ create-user.dto.ts 里的 class + class-validator 装饰器
 *
 * 对照：
 *   @NotBlank(message=...) ≈ @IsNotEmpty({ message: ... })
 *   @Size(min=3, max=32)   ≈ @Length({ min: 3, max: 32 })
 *   @Valid (Controller 上) ≈ 全局 ValidationPipe 对 body 的校验
 *
 * 注意包名是 jakarta.validation（原 javax.validation，Java EE 移交给
 * Eclipse 基金会后改名 —— 你在公司老项目里看到 javax.* 不用慌，是一个东西）。
 */
@Data
public class UserCreateDTO {

    @NotBlank(message = "username 不能为空")
    @Size(min = 3, max = 32, message = "username 长度须在 3-32 之间")
    private String username;

    @NotBlank(message = "password 不能为空")
    @Size(min = 6, max = 64, message = "password 长度须在 6-64 之间")
    private String password;

    @NotBlank(message = "nickname 不能为空")
    @Size(max = 64, message = "nickname 最长 64 个字符")
    private String nickname;
}
