package com.example.mall.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mall.common.BusinessException;
import com.example.mall.product.ProductCacheManager;
import com.example.mall.product.dto.ProductCreateDTO;
import com.example.mall.product.dto.ProductUpdateDTO;
import com.example.mall.product.dto.ProductVO;
import com.example.mall.product.dto.SkuVO;
import com.example.mall.product.entity.ProductSku;
import com.example.mall.product.entity.ProductSpu;
import com.example.mall.product.mapper.ProductSkuMapper;
import com.example.mall.product.mapper.ProductSpuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商品服务 —— 对照 im-server 的用户模块：同是三层，业务味道完全不同
 * 重点：读多写少的商品详情是缓存的经典场景（详情页 QPS 远高于改价）
 */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductSpuMapper spuMapper;
    private final ProductSkuMapper skuMapper;
    private final ProductCacheManager cacheManager;

    /** 创建商品：SPU + N 个 SKU 一个事务（≈ prisma.$transaction([create, createMany])） */
    @Transactional
    public Long create(ProductCreateDTO dto) {
        ProductSpu spu = new ProductSpu();
        spu.setName(dto.getName());
        spu.setCategory(dto.getCategory());
        spu.setDescription(dto.getDescription());
        spu.setStatus(1);
        spuMapper.insert(spu);

        dto.getSkus().forEach(skuDTO -> {
            ProductSku sku = new ProductSku();
            sku.setSpuId(spu.getId());
            sku.setSpecs(skuDTO.getSpecs());
            sku.setPrice(skuDTO.getPrice());
            sku.setStock(skuDTO.getStock());
            sku.setVersion(0);
            skuMapper.insert(sku);
        });
        return spu.getId();
    }

    /**
     * 商品详情（带 SKU 列表）—— @Cacheable 缓存
     * key = spuId，命中直接返回；im-server 缓存了群详情，同款套路
     */
    @Cacheable(cacheNames = "product-detail", key = "#spuId")
    public ProductVO detail(Long spuId) {
        ProductSpu spu = requireSpu(spuId);
        return toVO(spu, skuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getSpuId, spuId)));
    }

    /** 分页 + 关键字/分类筛选（公开接口：逛商品免登录） */
    public Page<ProductVO> page(long page, long size, String keyword, String category) {
        Page<ProductSpu> result = spuMapper.selectPage(Page.of(page, size),
                new LambdaQueryWrapper<ProductSpu>()
                        .eq(ProductSpu::getStatus, 1)   // 只看上架商品
                        .like(keyword != null && !keyword.isBlank(), ProductSpu::getName, keyword)
                        .eq(category != null && !category.isBlank(), ProductSpu::getCategory, category)
                        .orderByDesc(ProductSpu::getId));
        Page<ProductVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        // 列表页不带 SKU 明细（列表只展示 SPU 卡片），保持响应轻量
        voPage.setRecords(result.getRecords().stream()
                .map(spu -> toVO(spu, List.of())).toList());
        return voPage;
    }

    /**
     * 更新商品 —— 「延迟双删」的完整流程（对照 im-server 的 @CacheEvict 一删了事）：
     * 商品详情 QPS 高、改价又常见，简单 Cache Aside 有「旧值回填」竞态，所以要双删
     */
    @Transactional
    public void update(Long spuId, ProductUpdateDTO dto) {
        requireSpu(spuId);
        cacheManager.evictNow(spuId);   // 第一删：改库前

        ProductSpu spu = new ProductSpu();
        spu.setId(spuId);
        spu.setName(dto.getName());
        spu.setDescription(dto.getDescription());
        spu.setStatus(dto.getStatus());
        spuMapper.updateById(spu);

        if (dto.getPriceChanges() != null) {
            dto.getPriceChanges().forEach(change -> {
                ProductSku sku = new ProductSku();
                sku.setId(change.getSkuId());
                sku.setPrice(change.getPrice());
                int rows = skuMapper.updateById(sku);
                if (rows == 0) {
                    throw new BusinessException("SKU 不存在: " + change.getSkuId());
                }
            });
        }

        cacheManager.evictAfterDelay(spuId);   // 第二删：异步延迟 500ms（独立 Bean 才能让 @Async 生效）
    }

    private ProductSpu requireSpu(Long spuId) {
        ProductSpu spu = spuMapper.selectById(spuId);
        if (spu == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, 40410, "商品不存在");
        }
        return spu;
    }

    private ProductVO toVO(ProductSpu spu, List<ProductSku> skus) {
        ProductVO vo = new ProductVO();
        vo.setId(spu.getId());
        vo.setName(spu.getName());
        vo.setCategory(spu.getCategory());
        vo.setDescription(spu.getDescription());
        vo.setStatus(spu.getStatus());
        vo.setSkus(skus.stream().map(sku -> {
            SkuVO skuVO = new SkuVO();
            skuVO.setId(sku.getId());
            skuVO.setSpecs(sku.getSpecs());
            skuVO.setPrice(sku.getPrice());
            skuVO.setStock(sku.getStock());
            return skuVO;
        }).toList());
        return vo;
    }
}
