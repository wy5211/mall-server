package com.example.mall.order;

import java.util.Map;
import java.util.Set;

/**
 * 订单状态机 —— 用「合法流转表」把业务规则变成代码
 *
 *          ┌────────────┐  支付成功   ┌───────┐  发货   ┌──────────┐ 确认收货 ┌───────────┐
 *          │  CREATED   │ ─────────> │ PAID  │ ──────> │ SHIPPED  │ ───────> │ COMPLETED │
 *          │ （待支付）  │            └───────┘         └──────────┘          └───────────┘
 *          └────────────┘
 *           │         │
 *   用户取消 │         │ 超时未支付（定时任务）
 *           v         v
 *      ┌──────────┐ ┌────────┐
 *      │CANCELLED │ │ CLOSED │        ← 终态：一旦进入，任何流转都拒绝
 *      └──────────┘ └────────┘
 *
 * ⚠️ 状态机真正的价值不是画图，是「拒绝非法流转」：
 * 已取消的订单不能再支付、已支付的不能取消（要走退款流程）——
 * 所有状态变更都必须过 canTransitionTo 断言，杜绝「客户端传个 status 直接改库」
 */
public enum OrderStatus {

    CREATED,     // 已创建待支付
    PAID,        // 已支付
    SHIPPED,     // 已发货
    COMPLETED,   // 已完成
    CANCELLED,   // 用户取消（终态）
    CLOSED;      // 超时关闭（终态）

    /** 合法流转表：当前状态 -> 允许去的状态集合。Map.of 不可变，启动期就固定 */
    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            CREATED, Set.of(PAID, CANCELLED, CLOSED),
            PAID, Set.of(SHIPPED),
            SHIPPED, Set.of(COMPLETED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of(),
            CLOSED, Set.of());

    public boolean canTransitionTo(OrderStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }
}
