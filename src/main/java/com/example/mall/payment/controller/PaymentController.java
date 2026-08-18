package com.example.mall.payment.controller;

import com.example.mall.common.Result;
import com.example.mall.payment.dto.PayCallbackDTO;
import com.example.mall.payment.dto.PayCreateVO;
import com.example.mall.payment.service.PaymentService;
import com.example.mall.security.CurrentUser;
import com.example.mall.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Payment", description = "支付（模拟第三方）")
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @Operation(summary = "创建支付单（返回收银台参数）")
    @PostMapping("/{orderNo}")
    public Result<PayCreateVO> create(@CurrentUser LoginUser user, @PathVariable String orderNo) {
        return Result.ok(paymentService.createPay(user.userId(), orderNo));
    }

    /**
     * 第三方回调 —— 免登录（SecurityConfig 白名单），安全靠验签 + 防重放 + 幂等
     * 响应是纯文本 "success"/"fail"：真实第三方约定「返回非 success 会持续重投」，
     * 所以重复回调要返回 success 让对方停止投递，而不是报错
     */
    @Operation(summary = "支付回调（模拟第三方调用，验签+幂等）")
    @PostMapping("/callback")
    public String callback(@Valid @RequestBody PayCallbackDTO dto) {
        return paymentService.handleCallback(dto);
    }
}
