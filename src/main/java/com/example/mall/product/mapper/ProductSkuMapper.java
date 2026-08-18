package com.example.mall.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mall.product.entity.ProductSku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 库存操作的两个原子 SQL —— 整个电商项目防超卖的第一块基石
 *
 * 扣库存不是「查出 stock，减 1，再 update 回去」（两步之间别人也在减，超卖），
 * 而是一条带条件的原子 UPDATE：stock >= n 才扣 —— 数据库行锁保证同一行的并发 UPDATE 串行执行，
 * 影响行数=0 就是「库存不够」，业务层据此回滚
 */
@Mapper
public interface ProductSkuMapper extends BaseMapper<ProductSku> {

    /** 原子扣减：够扣才扣。返回影响行数（0=库存不足） */
    @Update("UPDATE product_sku SET stock = stock - #{quantity}, version = version + 1 " +
            "WHERE id = #{skuId} AND stock >= #{quantity}")
    int deductStock(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);

    /** 回滚库存：关单/取消时用（只加不判，回滚无失败理由） */
    @Update("UPDATE product_sku SET stock = stock + #{quantity} " +
            "WHERE id = #{skuId}")
    int restoreStock(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);
}
