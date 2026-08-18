package com.example.mall.seckill.event;

import com.example.mall.seckill.service.SeckillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 秒杀订单事件监听器 ≈ NestJS 的 @OnEvent('seckill.order')
 *
 * 独立 Bean + 外部调用（和 ProductCacheManager 同一个代理原理：@Async 才生效）
 * 慢 SQL 丢给线程池，抢购接口只等 Redis
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillOrderEventListener {

    private final SeckillService seckillService;

    @Async
    @EventListener
    public void onSeckillSuccess(SeckillOrderEvent event) {
        try {
            seckillService.createSeckillOrder(event.activityId(), event.userId());
        } catch (Exception e) {
            // 异步线程的异常没人接就静默消失 —— 必须自己记日志（生产：进重试队列/死信）
            log.error("秒杀订单落库失败 event={}", event, e);
        }
    }
}
