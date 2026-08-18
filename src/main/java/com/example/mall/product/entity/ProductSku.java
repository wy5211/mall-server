package com.example.mall.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SKU：可购买规格。三个教学点都在字段上：
 *
 * BigDecimal  金额类型 —— double 计算 0.1+0.2=0.30000000000000004，
 *             和你前端 JS 处理金额的坑同源（JS 里用分或 decimal.js，Java 里用 BigDecimal）
 * stock       库存 —— Phase 3 的并发战场
 * version     乐观锁 —— 「读-改-写」场景防并发覆盖（对比 IM 的行锁发号，两种锁思路）
 */
@Data
@TableName("product_sku")
public class ProductSku {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spuId;

    private String specs;

    private BigDecimal price;

    private Integer stock;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
