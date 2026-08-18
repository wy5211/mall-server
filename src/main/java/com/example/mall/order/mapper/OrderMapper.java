package com.example.mall.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mall.order.entity.Order;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderMapper extends BaseMapper<Order> {

    /**
     * 状态机 CAS 更新：只有当前状态符合预期才改 —— 并发安全的秘密
     * 「查状态 -> 判断 -> 改」两步之间别人可能改过，这条 SQL 把判断和改合成原子操作，
     * 影响行数=0 说明状态已被并发修改，业务层放弃或重查
     */
    @Update("UPDATE orders SET status = #{to} WHERE id = #{orderId} AND status = #{expected}")
    int casUpdateStatus(@Param("orderId") Long orderId,
                        @Param("expected") String expected,
                        @Param("to") String to);
}
