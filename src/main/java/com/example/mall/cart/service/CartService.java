package com.example.mall.cart.service;

import com.example.mall.cart.dto.CartItemVO;
import com.example.mall.common.BusinessException;
import com.example.mall.product.entity.ProductSku;
import com.example.mall.product.entity.ProductSpu;
import com.example.mall.product.mapper.ProductSkuMapper;
import com.example.mall.product.mapper.ProductSpuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 购物车 —— Redis Hash 当「主存储」（没有购物车表！）
 *
 * 结构：mall:cart:{userId} -> Hash{ skuId: quantity }
 *
 * 为什么敢用 Redis 当主库？
 *   购物车丢失可容忍（不是钱）、读写极频繁、天然按用户隔离 —— NoSQL 的舒适区
 * 反面（真实电商权衡）：
 *   Redis 宕机恢复可能丢最近几分钟、无法 SQL 分析（加购转化率报表要另导）——
 *   大厂常折中「Redis 主 + 异步落库备份」，教学版纯 Redis，注释讲清楚取舍
 *
 * 对照 IM：Redis 在 im-server 是「加速器」（缓存/在线态），在 mall 是「业务库」——
 * 同一个中间件，两种用法，认知升级点
 */
@Service
@RequiredArgsConstructor
public class CartService {

    private static final String CART_KEY_PREFIX = "mall:cart:";

    private final StringRedisTemplate redisTemplate;
    private final ProductSkuMapper skuMapper;
    private final ProductSpuMapper spuMapper;

    /** 加购：已有则累加（Redis Hash 的 HINCRBY 原子自增，无并发问题） */
    public void add(Long userId, Long skuId, int quantity) {
        requireValidSku(skuId);
        redisTemplate.opsForHash().increment(cartKey(userId), String.valueOf(skuId), quantity);
    }

    /** 改数量：0 = 移除该商品 */
    public void updateQuantity(Long userId, Long skuId, int quantity) {
        if (quantity <= 0) {
            remove(userId, skuId);
            return;
        }
        requireValidSku(skuId);
        redisTemplate.opsForHash().put(cartKey(userId), String.valueOf(skuId), String.valueOf(quantity));
    }

    public void remove(Long userId, Long skuId) {
        redisTemplate.opsForHash().delete(cartKey(userId), String.valueOf(skuId));
    }

    public void clear(Long userId) {
        redisTemplate.delete(cartKey(userId));
    }

    /** 下单成功后移除已购 SKU（order 域调用） */
    public void removeItems(Long userId, List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return;
        }
        redisTemplate.opsForHash().delete(cartKey(userId),
                skuIds.stream().map(String::valueOf).toArray());
    }

    /**
     * 购物车列表：Redis 只存 {skuId: qty}，价格/名称实时查 DB
     * —— 购物车里永远显示最新价（加购后降价/涨价都如实反映，电商正确姿势）
     */
    public List<CartItemVO> list(Long userId) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(cartKey(userId));
        if (entries.isEmpty()) {
            return List.of();
        }
        List<Long> skuIds = entries.keySet().stream().map(k -> Long.valueOf((String) k)).toList();
        Map<Long, ProductSku> skus = skuMapper.selectBatchIds(skuIds).stream()
                .collect(java.util.stream.Collectors.toMap(ProductSku::getId, s -> s));
        Map<Long, ProductSpu> spus = spuMapper.selectBatchIds(
                        skus.values().stream().map(ProductSku::getSpuId).distinct().toList()).stream()
                .collect(java.util.stream.Collectors.toMap(ProductSpu::getId, s -> s));

        return entries.entrySet().stream()
                .map(e -> {
                    ProductSku sku = skus.get(Long.valueOf((String) e.getKey()));
                    if (sku == null) {
                        return null;   // SKU 已下架/删除：列表里静默跳过（或标记失效，教学版跳过）
                    }
                    CartItemVO vo = new CartItemVO();
                    vo.setSkuId(sku.getId());
                    vo.setSpuId(sku.getSpuId());
                    ProductSpu spu = spus.get(sku.getSpuId());
                    vo.setSpuName(spu != null ? spu.getName() : "");
                    vo.setSpecs(sku.getSpecs());
                    vo.setPrice(sku.getPrice());
                    vo.setQuantity(Integer.valueOf((String) e.getValue()));
                    // BigDecimal 乘法：new BigDecimal(int) 精确，金额计算永远不出浮点
                    vo.setSubtotal(sku.getPrice().multiply(BigDecimal.valueOf(vo.getQuantity())));
                    return vo;
                })
                .filter(Objects::nonNull)
                .toList();
    }

    private void requireValidSku(Long skuId) {
        ProductSku sku = skuMapper.selectById(skuId);
        if (sku == null) {
            throw new BusinessException("SKU 不存在: " + skuId);
        }
        // 上架校验：查 SKU 所属 SPU 状态
        ProductSpu spu = spuMapper.selectById(sku.getSpuId());
        if (spu == null || spu.getStatus() == null || spu.getStatus() != 1) {
            throw new BusinessException("商品已下架，无法加购");
        }
    }

    private String cartKey(Long userId) {
        return CART_KEY_PREFIX + userId;
    }
}
