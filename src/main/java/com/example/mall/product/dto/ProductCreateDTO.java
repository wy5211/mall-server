package com.example.mall.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** @Valid 级联校验嵌套 DTO —— 和 NestJS 里 class-validator 递归验证嵌套对象一致 */
@Data
public class ProductCreateDTO {

    @NotBlank(message = "商品名不能为空")
    @Size(max = 128)
    private String name;

    @NotBlank(message = "分类不能为空")
    @Size(max = 32)
    private String category;

    @Size(max = 1024)
    private String description;

    @NotEmpty(message = "至少需要一个 SKU")
    @Valid
    private List<SkuCreateDTO> skus;
}
