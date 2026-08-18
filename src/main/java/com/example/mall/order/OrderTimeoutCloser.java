package com.example.mall.order;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.order.entity.Order;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 超时关单 —— 定时任务经典应用
 *
 * 流程：每 30s 扫一轮「CREATED 且创建时间超过阈值」的订单 ->
 *       CAS 改成 CLOSED（并发窗口内被支付的自动跳过）-> 回滚库存
 *
 * 为什么是独立 @Component 而不是 OrderService 里的方法？
 *   1. @Scheduled 调同类 @Transactional 方法不经过代理（ProductCacheManager 注释里讲过的坑）
 *   2. 定时任务本质是独立的「后台作业」，独立成类职责更清晰 —— 国内叫 XxxJob
 *
 * 生产环境的进阶替代（注释留坑）：
 *   延迟消息（RocketMQ 延迟级别 / RabbitMQ 死信队列）—— 下单时发一条 15 分钟后才投递的消息，
 *   消费时检查订单状态 —— 免扫描、精确到秒、无轮询空转。教学版用 @Scheduled 足够讲清语义
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutCloser {

    private final OrderMapper orderMapper;
    private final OrderService orderService;

    @Value("${order.timeout-minutes:10}")
    private long timeoutMinutes;

    /** fixedDelay：上一轮跑完再等 30s —— 避免轮次重叠（对比 fixedRate 固定节奏） */
    @Scheduled(fixedDelay = 30_000)
    public void scan() {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        // 每轮最多 100 单：大堆积时分批消化，防一次锁太多行/跑太久（慢启动）
        List<Order> timeouts = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, OrderStatus.CREATED.name())
                .lt(Order::getCreatedAt, deadline)
                .last("LIMIT 100"));
        if (timeouts.isEmpty()) {
            return;
        }
        log.info("超时关单扫描：{} 单待处理", timeouts.size());
        timeouts.forEach(this::closeOne);
    }

    /** 每单独立事务：一单失败不影响其他单（批量作业的常规粒度设计） */
    @Transactional
    public void closeOne(Order order) {
        int rows = orderMapper.casUpdateStatus(order.getId(),
                OrderStatus.CREATED.name(), OrderStatus.CLOSED.name());
        if (rows == 0) {
            // CAS 失败 = 扫描到现在这一瞬间，用户刚好支付了/取消了 —— 什么都不做，庆幸 CAS 救了我们
            log.info("订单 {} 状态已并发变化，跳过关单", order.getOrderNo());
            return;
        }
        orderService.restoreStockOf(order);
        log.info("订单 {} 超时关闭，库存已回滚", order.getOrderNo());
    }
}
