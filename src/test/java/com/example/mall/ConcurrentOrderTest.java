package com.example.mall;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mall.order.OrderStatus;
import com.example.mall.order.dto.OrderCreateDTO;
import com.example.mall.order.entity.Order;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.order.service.OrderService;
import com.example.mall.product.dto.ProductCreateDTO;
import com.example.mall.product.dto.SkuCreateDTO;
import com.example.mall.product.entity.ProductSku;
import com.example.mall.product.mapper.ProductSkuMapper;
import com.example.mall.product.service.ProductService;
import com.example.mall.user.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 并发压测（一）：普通下单 —— 200 线程同时抢 100 件库存
 *
 * 这是「防超卖」的灵魂验收：
 *   成功订单必须恰好 100（不多卖 = 没超卖；不少卖 = 没有误伤）
 *   DB 库存必须恰好 0（扣的和卖的一致）
 *
 * 原理就是那条原子 UPDATE（stock >= n 才扣）—— 数据库行锁让同一 SKU 的
 * 200 个 UPDATE 排队执行，每个执行时看到的是最新的 stock。没有分布式锁、
 * 没有应用层 synchronized，一条 SQL 就是全部 —— 简单方案先赢，这是工程直觉
 */
class ConcurrentOrderTest extends AbstractIntegrationTest {

    @Autowired
    private ProductService productService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private ProductSkuMapper skuMapper;
    @Autowired
    private UserService userService;

    @Test
    @DisplayName("200 并发抢 100 件：成功恰好 100 单、库存恰好 0、不超卖")
    void concurrentCreate_neverOversell() throws Exception {
        // --- 准备：一个用户 + 一个 100 件库存的 SKU ---
        Long userId = registerOneUser();
        Long skuId = createSkuWithStock(100, "9.90");

        // --- 200 线程对齐起跑（CountDownLatch ≈ 前端测试里的 Promise.all 对齐点） ---
        int threads = 200;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger soldOut = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            final String idempotentKey = UUID.randomUUID().toString();
            pool.execute(() -> {
                ready.countDown();
                try {
                    start.await();
                    orderService.create(userId, buildOrder(skuId, 1, idempotentKey));
                    success.incrementAndGet();
                } catch (Exception e) {
                    // 库存不足（40911）是预期内的输家
                    if (e.getMessage() != null && e.getMessage().contains("库存不足")) {
                        soldOut.incrementAndGet();
                    } else {
                        throw new RuntimeException(e);
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();   // 发令枪
        assertThat(done.await(30, TimeUnit.SECONDS)).as("所有线程应在 30s 内完成").isTrue();
        pool.shutdown();

        // --- 验收 ---
        ProductSku sku = skuMapper.selectById(skuId);
        Long orderCount = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, userId)
                .eq(Order::getStatus, OrderStatus.CREATED.name()));

        assertThat(success.get()).as("成功订单数（多卖=超卖，少卖=误伤）").isEqualTo(100);
        assertThat(soldOut.get()).as("库存不足的失败数").isEqualTo(100);
        assertThat(sku.getStock()).as("DB 剩余库存必须恰好为 0").isZero();
        assertThat(orderCount).as("落库订单数").isEqualTo(100);
    }

    private Long registerOneUser() {
        com.example.mall.user.dto.UserCreateDTO dto = new com.example.mall.user.dto.UserCreateDTO();
        dto.setUsername("stress" + System.nanoTime() % 1_000_000);
        dto.setPassword("password123");
        dto.setNickname("压测用户");
        return userService.create(dto);
    }

    private Long createSkuWithStock(int stock, String price) {
        ProductCreateDTO dto = new ProductCreateDTO();
        dto.setName("压测商品" + System.nanoTime() % 1_000_000);
        dto.setCategory("stress");
        SkuCreateDTO sku = new SkuCreateDTO();
        sku.setSpecs("默认规格");
        sku.setPrice(new BigDecimal(price));
        sku.setStock(stock);
        dto.setSkus(List.of(sku));
        Long spuId = productService.create(dto);
        return findFirstSku(spuId);
    }

    private Long findFirstSku(Long spuId) {
        return skuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getSpuId, spuId)).get(0).getId();
    }

    private OrderCreateDTO buildOrder(Long skuId, int quantity, String idempotentKey) {
        OrderCreateDTO dto = new OrderCreateDTO();
        OrderCreateDTO.OrderItemDTO item = new OrderCreateDTO.OrderItemDTO();
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        dto.setItems(List.of(item));
        dto.setReceiverName("测试");
        dto.setReceiverPhone("13800000000");
        dto.setReceiverAddress("测试地址");
        dto.setIdempotentKey(idempotentKey);
        return dto;
    }
}
