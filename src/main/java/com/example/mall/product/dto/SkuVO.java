package com.example.mall.product.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SkuVO {

    private Long id;

    private String specs;

    private BigDecimal price;

    private Integer stock;
}
