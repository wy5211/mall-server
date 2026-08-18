package com.example.mall;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.order.entity.Order;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.product.dto.ProductCreateDTO;
import com.example.mall.product.dto.SkuCreateDTO;
import com.example.mall.product.mapper.ProductSkuMapper;
import com.example.mall.product.service.ProductService;
import com.example.mall.seckill.dto.SeckillCreateDTO;
import com.example.mall.seckill.entity.SeckillActivity;
import com.example.mall.seckill.mapper.SeckillActivityMapper;
import com.example.mall.seckill.service.SeckillService;
import org.springframework.beans.factory.annotation.Autowired;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 并发压测（二）：秒杀 —— 200 个用户抢 50 件活动库存
 *
 * 与普通下单压测的对照（同一台机器两套数据，胜过千言）：
 *   普通下单：DB 行锁排队 —— 绝对正确，吞吐受限于单行 UPDATE 串行
 *   秒杀：Redis Lua 原子 —— 也在单 key 上串行，但内存操作，快一个量级，
 *         且把 DB 完全挡在身后（DB 只做异步记账）
 * 面试金句：秒杀不是「更高级的下单」，是「把库存的真相临时搬到离用户更近的地方」
 */
@Slf4j
class SeckillConcurrentTest extends AbstractIntegrationTest {

    @Autowired
    private ProductService productService;
    @Autowired
    private ProductSkuMapper skuMapper;
    @Autowired
    private SeckillService seckillService;
    @Autowired
    private SeckillActivityMapper activityMapper;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("200 人抢 50 件：成功恰好 50、Redis/DB 双清零、无重复中签")
    void concurrentSeckill_exactly50Winners() throws Exception {
        // --- 准备：SKU + 50 件库存的活动（时间窗：1 分钟前开始，10 分钟后结束） ---
        Long skuId = createSku();
        Long activityId = createOngoingActivity(skuId, 50);

        // --- 200 个不同用户同时抢 ---
        int threads = 200;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger winners = new AtomicInteger();
        AtomicInteger losers = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();

        long baseUserId = 1_000_000L;   // 虚构 userId（participate 只写 Redis 和订单，无 FK 约束，测试库无妨）
        for (int i = 0; i < threads; i++) {
            final long userId = baseUserId + i;
            pool.execute(() -> {
                ready.countDown();
                try {
                    start.await();
                    String result = seckillService.participate(userId, activityId);
                    if (result.contains("成功")) {
                        winners.incrementAndGet();
                    } else if (result.contains("售罄")) {
                        losers.incrementAndGet();
                    } else {
                        log.warn("非预期结果: {}", result);
                    }
                } catch (Exception e) {
                    if (e.getMessage() != null && e.getMessage().contains("重复")) {
                        duplicates.incrementAndGet();
                    } else {
                        log.error("抢购异常", e);
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        // --- 异步落库完成后再断言（事件监听器是 @Async，等它追上来） ---
        awaitOrderPersisted(activityId, 50);

        String redisStock = redisTemplate.opsForValue().get("seckill:stock:" + activityId);
        SeckillActivity activity = activityMapper.selectById(activityId);

        assertThat(winners.get()).as("中签人数必须恰好 50").isEqualTo(50);
        assertThat(losers.get()).as("售罄人数").isEqualTo(150);
        assertThat(redisStock).as("Redis 库存清零").isEqualTo("0");
        assertThat(activity.getAvailableStock()).as("DB 记账清零").isZero();
    }

    /** 轮询等异步订单落库（@Async 没有确定性完成信号，测试里轮询是标准做法） */
    private void awaitOrderPersisted(Long activityId, int expected) throws InterruptedException {
        String idempotentPrefix = "seckill:" + activityId + ":";
        for (int i = 0; i < 20; i++) {
            Long count = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                    .likeRight(Order::getIdempotentKey, idempotentPrefix));
            if (count != null && count >= expected) {
                return;
            }
            Thread.sleep(300);
        }
    }

    private Long createSku() {
        ProductCreateDTO dto = new ProductCreateDTO();
        dto.setName("秒杀商品" + System.nanoTime() % 1_000_000);
        dto.setCategory("seckill");
        SkuCreateDTO sku = new SkuCreateDTO();
        sku.setSpecs("红色");
        sku.setPrice(new BigDecimal("199.00"));
        sku.setStock(10000);   // 普通库存充足 —— 秒杀库存独立于普通库存（双轨制）
        dto.setSkus(List.of(sku));
        Long spuId = productService.create(dto);
        return skuMapper.selectList(new LambdaQueryWrapper<com.example.mall.product.entity.ProductSku>()
                .eq(com.example.mall.product.entity.ProductSku::getSpuId, spuId)).get(0).getId();
    }

    /** Service 层直调不触发 @Future 校验（那是 Web 层的事），可以自由设时间窗 */
    private Long createOngoingActivity(Long skuId, int stock) {
        SeckillCreateDTO dto = new SeckillCreateDTO();
        dto.setName("午夜秒杀" + System.nanoTime() % 1_000_000);
        dto.setSkuId(skuId);
        dto.setActivityPrice(new BigDecimal("99.00"));
        dto.setTotalStock(stock);
        dto.setStartAt(LocalDateTime.now().minusMinutes(1));
        dto.setEndAt(LocalDateTime.now().plusMinutes(10));
        return seckillService.createActivity(dto);
    }
}
