package com.example.mall.seckill.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SeckillActivityVO {

    private Long id;

    private String name;

    private Long skuId;

    private BigDecimal activityPrice;

    /** Redis 实时余量（读 Redis 而非 DB —— 观察抢购时这数字往下跳，很直观） */
    private Integer remainingStock;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    private String phase;   // NOT_STARTED / RUNNING / ENDED（服务端算好，前端免判断）
}
