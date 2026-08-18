package com.example.mall.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SkuCreateDTO {

    @NotBlank(message = "specs 不能为空")
    @Size(max = 128, message = "specs 最长 128")
    private String specs;

    @NotNull(message = "price 不能为空")
    @Positive(message = "price 必须大于 0")
    private BigDecimal price;

    @NotNull(message = "stock 不能为空")
    @PositiveOrZero(message = "stock 不能为负数")
    private Integer stock;
}
