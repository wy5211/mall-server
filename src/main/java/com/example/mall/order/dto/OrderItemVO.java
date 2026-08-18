package com.example.mall.order.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class OrderItemVO {

    private Long skuId;

    private String skuSpecs;

    private BigDecimal price;

    private Integer quantity;
}
