package com.example.mall.product.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mall.common.Result;
import com.example.mall.product.dto.ProductCreateDTO;
import com.example.mall.product.dto.ProductUpdateDTO;
import com.example.mall.product.dto.ProductVO;
import com.example.mall.product.service.ProductService;
import com.example.mall.security.CurrentUser;
import com.example.mall.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 注意白名单（SecurityConfig）：GET /api/products/** 免登录逛，POST/PUT 需登录（商家/管理员语义）
 * 真实项目里「谁能上架商品」是 RBAC 角色（ROLE_MERCHANT），教学版用登录即可，注释留坑
 */
@Tag(name = "Product", description = "商品模块")
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @Operation(summary = "创建商品（含 SKU）")
    @PostMapping
    public Result<Long> create(@CurrentUser LoginUser user, @Valid @RequestBody ProductCreateDTO dto) {
        return Result.ok(productService.create(dto));
    }

    @Operation(summary = "商品详情（缓存）")
    @GetMapping("/{spuId}")
    public Result<ProductVO> detail(@PathVariable Long spuId) {
        return Result.ok(productService.detail(spuId));
    }

    @Operation(summary = "商品分页搜索")
    @GetMapping
    public Result<Page<ProductVO>> page(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String category) {
        return Result.ok(productService.page(page, size, keyword, category));
    }

    @Operation(summary = "更新商品（延迟双删演示）")
    @PutMapping("/{spuId}")
    public Result<Void> update(@CurrentUser LoginUser user,
                               @PathVariable Long spuId,
                               @Valid @RequestBody ProductUpdateDTO dto) {
        productService.update(spuId, dto);
        return Result.ok(null);
    }
}
