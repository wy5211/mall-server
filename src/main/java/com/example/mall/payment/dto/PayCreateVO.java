package com.example.mall.payment.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 「收银台参数」—— 模拟第三方支付（微信/支付宝）的收银台跳转参数
 * 真实流程：后端调统一下单 API -> 返回 prepay_id/支付链接 -> 前端唤起支付
 * 教学模拟：返回带签名的参数 + 回调 URL，测试脚本拿它直接调 callback 接口
 */
@Data
@Builder
public class PayCreateVO {

    private String payNo;

    private String orderNo;

    private BigDecimal amount;

    /** 已签名的参数集（含 sign），原样 POST 到 callback 即可 */
    private Map<String, String> signedParams;

    /** 模拟回调地址（生产是第三方配置的 notify_url） */
    private String callbackUrl;
}
