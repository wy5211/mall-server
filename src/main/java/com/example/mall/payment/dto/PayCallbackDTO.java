package com.example.mall.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 第三方回调报文（模拟）
 * 验签套路与微信支付一致：参数排序拼接 + 密钥 HMAC + 传回 sign 字段
 */
@Data
public class PayCallbackDTO {

    @NotBlank
    private String payNo;

    @NotBlank
    private String orderNo;

    @NotNull
    private BigDecimal amount;

    @NotNull
    private Long timestamp;

    @NotBlank
    private String nonce;

    @NotBlank
    private String sign;

    /** 回调结果标识：真实第三方是 result_code=SUCCESS 之类，简化为布尔 */
    @NotNull
    private Boolean paid;
}
