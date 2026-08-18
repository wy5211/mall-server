package com.example.mall.product;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 商品缓存的删除助手 —— 延迟双删的载体
 *
 * 为什么是独立类而不是 ProductService 里的一个 @Async 方法？
 * ⚠️ Spring AOP 的经典坑：@Async/@Transactional 都基于「代理对象」生效，
 * this.asyncMethod() 走的是原始对象（this），不经过代理 —— 注解直接失效、静默不异步。
 * 所以异步方法必须放到别的 Bean 里，通过注入调用才走代理。
 * （NestJS 没这个问题，因为 Nest 全程容器分发；Java 的 this 是裸对象）
 *
 * 延迟双删（Cache Aside 的补丁）解决「更新 DB 后、删缓存前的瞬间，并发读把旧值写回缓存」：
 *   1. 改 DB 前删一次缓存（让并发读去 DB 拿旧值也没关系，马上要更新了）
 *   2. 改 DB
 *   3. 延迟几百毫秒再删一次（把步骤 1-2 间隙被并发读回填的旧值清掉）
 * 第二次删除的延迟要大于「一次读请求的耗时」，500ms 是常用值
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProductCacheManager {

    private final CacheManager cacheManager;

    public void evictNow(Long spuId) {
        Cache cache = cacheManager.getCache("product-detail");
        if (cache != null) {
            cache.evict(spuId);
        }
    }

    /** @Async：丢给线程池执行，调用方立即返回不阻塞 */
    @Async
    public void evictAfterDelay(Long spuId) {
        try {
            TimeUnit.MILLISECONDS.sleep(500);
            evictNow(spuId);
            log.debug("延迟双删完成 spuId={}", spuId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
