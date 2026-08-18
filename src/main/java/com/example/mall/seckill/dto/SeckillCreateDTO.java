package com.example.mall.seckill.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SeckillCreateDTO {

    @NotBlank
    private String name;

    @NotNull(message = "skuId 不能为空")
    private Long skuId;

    @NotNull(message = "activityPrice 不能为空")
    @Positive(message = "秒杀价必须大于 0")
    private BigDecimal activityPrice;

    @NotNull
    @Positive(message = "totalStock 必须大于 0")
    private Integer totalStock;

    @NotNull
    @Future(message = "开始时间必须在未来")
    private LocalDateTime startAt;

    @NotNull
    @Future(message = "结束时间必须在未来")
    private LocalDateTime endAt;
}
