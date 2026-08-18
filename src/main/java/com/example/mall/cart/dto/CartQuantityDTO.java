package com.example.mall.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CartQuantityDTO {

    @NotNull(message = "quantity 不能为空")
    @Min(value = 0, message = "quantity 不能为负")
    @Max(value = 99, message = "单 SKU 最多 99 件")
    private Integer quantity;
}
