package com.example.mall.seckill.event;

/**
 * 秒杀成功事件 —— Spring 进程内事件（≈ NestJS EventEmitter 的 emit）
 *
 * 为什么发事件而不是同步下单？
 *   Lua 扣减成功的那一刻就要给用户响应（抢到了！），DB 写入（订单+记账）慢，
 *   放到异步线程做 —— 秒杀接口的 RT 从「DB 事务耗时」降到「一次 Redis 往返」。
 *
 * 局限（生产进阶注释）：
 *   Spring 事件是进程内的，应用重启会丢。生产用 MQ（RocketMQ 事务消息）：
 *   Redis 扣减 -> 发消息（失败回滚 Redis）-> 消费者落库 —— 可靠性和这次教学等价性更好。
 */
public record SeckillOrderEvent(Long activityId, Long userId) {
}
