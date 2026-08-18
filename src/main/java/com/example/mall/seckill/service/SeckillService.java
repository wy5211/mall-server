package com.example.mall.seckill.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.common.BusinessException;
import com.example.mall.order.OrderNoGenerator;
import com.example.mall.order.OrderStatus;
import com.example.mall.order.entity.Order;
import com.example.mall.order.entity.OrderItem;
import com.example.mall.order.mapper.OrderItemMapper;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.product.entity.ProductSku;
import com.example.mall.product.mapper.ProductSkuMapper;
import com.example.mall.seckill.SeckillScripts;
import com.example.mall.seckill.dto.SeckillActivityVO;
import com.example.mall.seckill.dto.SeckillCreateDTO;
import com.example.mall.seckill.entity.SeckillActivity;
import com.example.mall.seckill.event.SeckillOrderEvent;
import com.example.mall.seckill.mapper.SeckillActivityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 秒杀服务 —— 高并发三层的完整实现
 *
 * 第一层 接口限流   @RateLimit（Controller 上）—— 挡掉大部分无效流量
 * 第二层 Redis+Lua 原子判断+扣减 —— 挡住所有超卖/重复（本类 participate）
 * 第三层 异步落库   Spring Event -> 订单 + 活动库存记账
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeckillService {

    private static final String STOCK_KEY = "seckill:stock:";
    private static final String BOUGHT_KEY = "seckill:bought:";
    private static final String INFO_KEY = "seckill:info:";

    private final SeckillActivityMapper activityMapper;
    private final ProductSkuMapper skuMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderNoGenerator orderNoGenerator;
    private final StringRedisTemplate redisTemplate;
    private final RedissonClient redissonClient;
    private final ApplicationEventPublisher eventPublisher;

    /** Lua 脚本对象（预编译，Spring 帮你处理脚本体加载和 resultType） */
    private final DefaultRedisScript<Long> participateScript = new DefaultRedisScript<>(SeckillScripts.PARTICIPATE, Long.class);

    /** 建活动 + Redis 预热 */
    @Transactional
    public Long createActivity(SeckillCreateDTO dto) {
        ProductSku sku = skuMapper.selectById(dto.getSkuId());
        if (sku == null) {
            throw new BusinessException("SKU 不存在");
        }
        SeckillActivity activity = new SeckillActivity();
        activity.setName(dto.getName());
        activity.setSkuId(dto.getSkuId());
        activity.setActivityPrice(dto.getActivityPrice());
        activity.setTotalStock(dto.getTotalStock());
        activity.setAvailableStock(dto.getTotalStock());
        activity.setStartAt(dto.getStartAt());
        activity.setEndAt(dto.getEndAt());
        activity.setStatus(1);
        activityMapper.insert(activity);

        warmUp(activity);
        return activity.getId();
    }

    /** Redis 预热：库存/时间窗/已购集合三件套（Redisson 锁防并发预热写脏） */
    public void warmUp(SeckillActivity activity) {
        // Redisson 分布式锁：管理员重复点「预热」、定时任务同时跑时，
        // 同一活动的初始化必须串行。tryLock 拿不到就等 3s，再拿不到放弃本轮
        RLock lock = redissonClient.getLock("mall:lock:seckill-warmup:" + activity.getId());
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                throw new BusinessException("预热锁竞争超时，请重试");
            }
            redisTemplate.opsForValue().set(STOCK_KEY + activity.getId(),
                    String.valueOf(activity.getAvailableStock()));
            redisTemplate.delete(BOUGHT_KEY + activity.getId());   // 重新预热 = 清空已购（管理动作）
            redisTemplate.delete(INFO_KEY + activity.getId());
            redisTemplate.opsForHash().putAll(INFO_KEY + activity.getId(), Map.of(
                    "start_ts", String.valueOf(activity.getStartAt().toEpochSecond(ZoneOffset.of("+8"))),
                    "end_ts", String.valueOf(activity.getEndAt().toEpochSecond(ZoneOffset.of("+8")))));
            log.info("秒杀活动预热完成 id={} stock={}", activity.getId(), activity.getAvailableStock());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("预热被中断");
        } finally {
            // finally 里解锁：无论成败锁必须归还 —— 分布式锁的头号纪律
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 抢购 —— 一次 Redis 往返完成全部判断（时间窗/防重复/库存）
     * 对照普通下单（OrderService.create 走 DB 行锁）：两条路线的取舍一目了然
     */
    public String participate(Long userId, Long activityId) {
        Long result = redisTemplate.execute(participateScript,
                List.of(STOCK_KEY + activityId, BOUGHT_KEY + activityId, INFO_KEY + activityId),
                String.valueOf(userId));
        long code = result == null ? -1 : result;
        return switch ((int) code) {
            case 1 -> {
                // 抢购成功：发事件异步落库（订单创建在监听器里）
                eventPublisher.publishEvent(new SeckillOrderEvent(activityId, userId));
                yield "抢购成功，订单生成中";
            }
            case 0 -> "已售罄";
            case -1 -> throw new BusinessException(HttpStatus.NOT_FOUND, 40440, "活动不存在或未预热");
            case -2 -> "活动尚未开始";
            case -3 -> "活动已结束";
            case -4 -> "您已参与过该活动";
            default -> throw new IllegalStateException("未知脚本返回码: " + code);
        };
    }

    /**
     * 异步落库（事件监听器调用）：活动库存记账 + 创建秒杀订单
     * 幂等天然成立：idempotentKey = seckill:{activityId}:{userId}（Redis SISMEMBER 已挡重复，
     * 唯一索引是落库侧的第二道保险）
     */
    @Transactional
    public void createSeckillOrder(Long activityId, Long userId) {
        SeckillActivity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            log.error("秒杀落库失败：活动不存在 id={}", activityId);
            return;
        }
        int rows = activityMapper.deductAvailableStock(activityId);
        if (rows == 0) {
            // Redis 与 DB 短暂不一致的极端窗口，对账任务该出场了（生产进阶，注释留坑）
            log.error("秒杀落库异常：DB 活动库存不足 activityId={} userId={}", activityId, userId);
            return;
        }

        ProductSku sku = skuMapper.selectById(activity.getSkuId());
        Order order = new Order();
        order.setOrderNo(orderNoGenerator.next());
        order.setUserId(userId);
        order.setStatus(OrderStatus.CREATED.name());
        order.setTotalAmount(activity.getActivityPrice());
        order.setReceiverName("秒杀用户");
        order.setReceiverPhone("0000000000");
        order.setReceiverAddress("秒杀订单，等待补充收货信息");
        order.setIdempotentKey("seckill:" + activityId + ":" + userId);
        try {
            orderMapper.insert(order);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            log.info("秒杀订单重复落库拦截 activityId={} userId={}", activityId, userId);
            return;   // 事件重复投递等场景，唯一索引兜底
        }

        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setSkuId(activity.getSkuId());
        item.setSkuSpecs(sku != null ? sku.getSpecs() : "秒杀商品");
        item.setPrice(activity.getActivityPrice());
        item.setQuantity(1);
        orderItemMapper.insert(item);
        log.info("秒杀订单落库 orderNo={} activityId={} userId={}", order.getOrderNo(), activityId, userId);
    }

    /** 活动列表（公开）：余量读 Redis，phase 服务端算好 */
    public List<SeckillActivityVO> listActivities() {
        List<SeckillActivity> activities = activityMapper.selectList(
                new LambdaQueryWrapper<SeckillActivity>().eq(SeckillActivity::getStatus, 1));
        LocalDateTime now = LocalDateTime.now();
        return activities.stream().map(a -> {
            SeckillActivityVO vo = new SeckillActivityVO();
            vo.setId(a.getId());
            vo.setName(a.getName());
            vo.setSkuId(a.getSkuId());
            vo.setActivityPrice(a.getActivityPrice());
            vo.setStartAt(a.getStartAt());
            vo.setEndAt(a.getEndAt());
            vo.setPhase(now.isBefore(a.getStartAt()) ? "NOT_STARTED"
                    : now.isAfter(a.getEndAt()) ? "ENDED" : "RUNNING");
            String stock = redisTemplate.opsForValue().get(STOCK_KEY + a.getId());
            vo.setRemainingStock(stock != null ? Integer.parseInt(stock) : a.getAvailableStock());
            return vo;
        }).toList();
    }
}
