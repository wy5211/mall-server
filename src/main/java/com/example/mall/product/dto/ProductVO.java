package com.example.mall.product.dto;

import lombok.Data;

import java.util.List;

@Data
public class ProductVO {

    private Long id;

    private String name;

    private String category;

    private String description;

    private Integer status;

    private List<SkuVO> skus;
}
