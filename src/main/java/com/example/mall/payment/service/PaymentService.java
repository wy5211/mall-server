package com.example.mall.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.common.BusinessException;
import com.example.mall.order.OrderStatus;
import com.example.mall.order.entity.Order;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.order.service.OrderService;
import com.example.mall.payment.dto.PayCallbackDTO;
import com.example.mall.payment.dto.PayCreateVO;
import com.example.mall.payment.entity.PayLog;
import com.example.mall.payment.mapper.PayLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.UUID;

/**
 * 支付服务 —— 模拟第三方支付的完整闭环
 * （真实对接微信/支付宝时，本类对应「统一下单 + 验签回调」两段，业务骨架完全一致）
 *
 * 安全三板斧（回调接口是公网裸奔的，谁都能 POST 你）：
 *   1. 验签：参数排序拼接 + HMAC-SHA256(密钥) —— 伪造请求算不出正确 sign
 *   2. 防重放：timestamp 超过 ±5 分钟拒绝 —— 截获的合法报文不能无限期重发
 *   3. 幂等：uk_pay_no + 状态机 —— 第三方「至少一次」投递下，重复回调只入账一次
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final long MAX_CLOCK_SKEW_SECONDS = 300;   // 回调时间戳容差 5 分钟

    private final PayLogMapper payLogMapper;
    private final OrderMapper orderMapper;
    private final OrderService orderService;

    @Value("${payment.hmac-secret}")
    private String hmacSecret;

    /** 创建支付单：校验订单 -> 生成 payNo -> 返回带签名的「收银台参数」 */
    public PayCreateVO createPay(Long userId, String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo));
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, 40430, "订单不存在");
        }
        if (!OrderStatus.CREATED.name().equals(order.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, 40930,
                    "订单状态不支持支付: " + order.getStatus());
        }

        String payNo = "PAY" + orderNo + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        TreeMap<String, String> params = new TreeMap<>();   // TreeMap = 自动按 key 排序
        params.put("payNo", payNo);
        params.put("orderNo", orderNo);
        params.put("amount", order.getTotalAmount().toPlainString());
        long ts = System.currentTimeMillis() / 1000;
        params.put("timestamp", String.valueOf(ts));
        String nonce = UUID.randomUUID().toString().replace("-", "");
        params.put("nonce", nonce);
        params.put("sign", sign(params));   // sign 不参与自身拼接（见 sign() 内部处理）

        return PayCreateVO.builder()
                .payNo(payNo)
                .orderNo(orderNo)
                .amount(order.getTotalAmount())
                .signedParams(params)
                .callbackUrl("/api/payments/callback")
                .build();
    }

    /**
     * 第三方回调处理（幂等）—— 注意这个方法的「检查-处理」顺序就是防御纵深
     */
    @Transactional
    public String handleCallback(PayCallbackDTO dto) {
        // 1. 验签
        TreeMap<String, String> params = new TreeMap<>();
        params.put("payNo", dto.getPayNo());
        params.put("orderNo", dto.getOrderNo());
        params.put("amount", dto.getAmount().toPlainString());
        params.put("timestamp", String.valueOf(dto.getTimestamp()));
        params.put("nonce", dto.getNonce());
        if (!sign(params).equalsIgnoreCase(dto.getSign())) {
            log.warn("回调验签失败 payNo={}", dto.getPayNo());
            throw new BusinessException(HttpStatus.FORBIDDEN, 40330, "签名校验失败");
        }

        // 2. 防重放
        long now = System.currentTimeMillis() / 1000;
        if (Math.abs(now - dto.getTimestamp()) > MAX_CLOCK_SKEW_SECONDS) {
            throw new BusinessException(HttpStatus.FORBIDDEN, 40331, "回调时间戳过期（疑似重放）");
        }

        // 3. 幂等：同 payNo 已成功入账 -> 直接返回成功（第三方要求：重复回调也回 success 止损重投）
        PayLog existing = payLogMapper.selectOne(new LambdaQueryWrapper<PayLog>()
                .eq(PayLog::getPayNo, dto.getPayNo()));
        if (existing != null && PayLog.SUCCESS.equals(existing.getStatus())) {
            log.info("重复回调，已入账 payNo={}", dto.getPayNo());
            return "success";
        }

        // 4. 业务校验 + 入账
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, dto.getOrderNo()));
        if (order == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, 40430, "订单不存在");
        }
        // 金额必须与订单一致（防「改小金额支付」攻击）
        // ⚠️ BigDecimal 陷阱：equals 连小数位一起比（99.0 != 99.00），比数值必须用 compareTo==0
        if (order.getTotalAmount().compareTo(dto.getAmount()) != 0) {
            saveLog(dto, order, PayLog.FAIL, "金额不匹配");
            throw new BusinessException("支付金额与订单不符");
        }

        if (Boolean.TRUE.equals(dto.getPaid())) {
            orderService.transition(order, OrderStatus.PAID);   // 状态机断言（已支付订单的重复回调在这被挡）
            saveLog(dto, order, PayLog.SUCCESS, null);
            log.info("支付成功 orderNo={} payNo={}", dto.getOrderNo(), dto.getPayNo());
            return "success";
        } else {
            saveLog(dto, order, PayLog.FAIL, "第三方返回支付失败");
            return "fail";
        }
    }

    private void saveLog(PayCallbackDTO dto, Order order, String status, String failReason) {
        PayLog payLog = new PayLog();
        payLog.setPayNo(dto.getPayNo());
        payLog.setOrderNo(dto.getOrderNo());
        payLog.setUserId(order.getUserId());
        payLog.setAmount(dto.getAmount());
        payLog.setStatus(status);
        payLog.setFailReason(failReason);
        try {
            payLogMapper.insert(payLog);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 并发重复回调撞唯一索引：后者直接忽略（幂等兜底）
            log.info("并发回调去重 payNo={}", dto.getPayNo());
        }
    }

    /**
     * HMAC-SHA256 签名：参数按 key 排序 -> k1=v1&k2=v2（跳过空值）-> 加密 -> hex
     * ≈ 微信支付 V2 的 MD5 签名 / V3 的 RSA 签名，思想同源：拼接规则 + 密钥 + 摘要算法
     */
    private String sign(TreeMap<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (v != null && !v.isBlank() && !"sign".equals(k)) {
                if (!sb.isEmpty()) {
                    sb.append('&');
                }
                sb.append(k).append('=').append(v);
            }
        });
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);   // Java 17+ 的 hex 工具
        } catch (Exception e) {
            throw new IllegalStateException("签名计算失败", e);
        }
    }
}
