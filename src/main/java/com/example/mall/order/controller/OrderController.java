package com.example.mall.order.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mall.annotation.RateLimit;
import com.example.mall.common.Result;
import com.example.mall.order.dto.OrderCreateDTO;
import com.example.mall.order.dto.OrderVO;
import com.example.mall.order.service.OrderService;
import com.example.mall.security.CurrentUser;
import com.example.mall.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Order", description = "订单模块")
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /** 下单接口限流：每用户每秒 2 次 —— 防脚本刷单 */
    @Operation(summary = "创建订单（幂等）")
    @RateLimit(key = "create-order", limit = 2, windowSeconds = 1)
    @PostMapping
    public Result<OrderVO> create(@CurrentUser LoginUser user, @Valid @RequestBody OrderCreateDTO dto) {
        return Result.ok(orderService.create(user.userId(), dto));
    }

    @Operation(summary = "订单详情")
    @GetMapping("/{orderId}")
    public Result<OrderVO> detail(@CurrentUser LoginUser user, @PathVariable Long orderId) {
        return Result.ok(orderService.detail(user.userId(), orderId));
    }

    @Operation(summary = "我的订单（分页）")
    @GetMapping
    public Result<Page<OrderVO>> myOrders(@CurrentUser LoginUser user,
                                          @RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orderService.myOrders(user.userId(), page, size));
    }

    @Operation(summary = "取消订单（仅待支付）")
    @PostMapping("/{orderId}/cancel")
    public Result<Void> cancel(@CurrentUser LoginUser user, @PathVariable Long orderId) {
        orderService.cancel(user.userId(), orderId);
        return Result.ok(null);
    }
}
