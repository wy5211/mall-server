package com.example.mall.cart.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CartItemVO {

    private Long skuId;

    private Long spuId;

    private String spuName;

    private String specs;

    private BigDecimal price;

    private Integer quantity;

    /** 小计 = price * quantity（BigDecimal 乘法，演示金额计算） */
    private BigDecimal subtotal;
}
