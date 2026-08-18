package com.example.mall.seckill.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mall.seckill.entity.SeckillActivity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SeckillActivityMapper extends BaseMapper<SeckillActivity> {

    /**
     * 异步落库的原子扣减：Redis 放行后这里只做「记账」，
     * 条件 available_stock >= 1 防御 Redis 与 DB 短暂不一致的极端窗口
     */
    @Update("UPDATE seckill_activity SET available_stock = available_stock - 1 " +
            "WHERE id = #{id} AND available_stock >= 1")
    int deductAvailableStock(@Param("id") Long id);
}
