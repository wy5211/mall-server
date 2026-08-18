package com.example.mall.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 订单项：price/specs 是下单时刻的快照 —— 之后商品改价改规格，历史订单纹丝不动 */
@Data
@TableName("order_item")
public class OrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long skuId;

    private String skuSpecs;

    private BigDecimal price;

    private Integer quantity;

    private LocalDateTime createdAt;
}
