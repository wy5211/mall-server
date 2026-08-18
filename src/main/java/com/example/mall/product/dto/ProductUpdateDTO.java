package com.example.mall.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 改名/改描述/上下架/改价（partial update）
 * priceChanges：只改指定 SKU 的价格 —— 触发「延迟双删」流程
 */
@Data
public class ProductUpdateDTO {

    private String name;

    private String description;

    /** null=不动；1=上架 0=下架 */
    private Integer status;

    @Valid
    private List<PriceChangeDTO> priceChanges;

    @Data
    public static class PriceChangeDTO {
        @NotNull(message = "skuId 不能为空")
        private Long skuId;

        @NotNull(message = "price 不能为空")
        @Positive(message = "price 必须大于 0")
        private BigDecimal price;
    }
}
