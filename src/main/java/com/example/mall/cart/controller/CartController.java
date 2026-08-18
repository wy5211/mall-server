package com.example.mall.cart.controller;

import com.example.mall.cart.dto.CartAddDTO;
import com.example.mall.cart.dto.CartItemVO;
import com.example.mall.cart.service.CartService;
import com.example.mall.common.Result;
import com.example.mall.security.CurrentUser;
import com.example.mall.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Cart", description = "购物车（Redis 存储）")
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @Operation(summary = "加购（已存在则累加数量）")
    @PostMapping("/items")
    public Result<Void> add(@CurrentUser LoginUser user, @Valid @RequestBody CartAddDTO dto) {
        cartService.add(user.userId(), dto.getSkuId(), dto.getQuantity());
        return Result.ok(null);
    }

    @Operation(summary = "改数量（0=移除）")
    @PutMapping("/items/{skuId}")
    public Result<Void> updateQuantity(@CurrentUser LoginUser user,
                                       @PathVariable Long skuId,
                                       @RequestBody com.example.mall.cart.dto.CartQuantityDTO dto) {
        cartService.updateQuantity(user.userId(), skuId, dto.getQuantity());
        return Result.ok(null);
    }

    @Operation(summary = "移除单个商品")
    @DeleteMapping("/items/{skuId}")
    public Result<Void> remove(@CurrentUser LoginUser user, @PathVariable Long skuId) {
        cartService.remove(user.userId(), skuId);
        return Result.ok(null);
    }

    @Operation(summary = "购物车列表（实时价格）")
    @GetMapping
    public Result<List<CartItemVO>> list(@CurrentUser LoginUser user) {
        return Result.ok(cartService.list(user.userId()));
    }

    @Operation(summary = "清空购物车")
    @DeleteMapping
    public Result<Void> clear(@CurrentUser LoginUser user) {
        cartService.clear(user.userId());
        return Result.ok(null);
    }
}
