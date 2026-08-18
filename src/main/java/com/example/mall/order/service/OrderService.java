package com.example.mall.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mall.cart.service.CartService;
import com.example.mall.common.BusinessException;
import com.example.mall.order.OrderNoGenerator;
import com.example.mall.order.OrderStatus;
import com.example.mall.order.dto.OrderCreateDTO;
import com.example.mall.order.dto.OrderItemVO;
import com.example.mall.order.dto.OrderVO;
import com.example.mall.order.entity.Order;
import com.example.mall.order.entity.OrderItem;
import com.example.mall.order.mapper.OrderItemMapper;
import com.example.mall.order.mapper.OrderMapper;
import com.example.mall.product.entity.ProductSku;
import com.example.mall.product.mapper.ProductSkuMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * 订单服务 —— 电商后端的心脏，把 Phase 3 的四个课题全部串起来：
 * 多表事务 / 三层幂等 / 状态机 / 原子扣库存
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductSkuMapper skuMapper;
    private final CartService cartService;
    private final OrderNoGenerator orderNoGenerator;

    /**
     * 创建订单 —— 一个事务里的完整编排（任一步失败全部回滚，包括已扣的库存）：
     *
     * 1. 幂等预检：同 idempotentKey 的订单已存在？直接返回它（重复点击的 99% 场景）
     * 2. 原子扣库存：deductStock 条件 UPDATE，0 行 = 库存不足，抛异常回滚一切
     * 3. 计算总额：SKU 实时价 * 数量（BigDecimal，金额永远不出浮点）
     * 4. 落订单 + 订单项（价格/规格快照）
     * 5. 清购物车
     *
     * 极端并发（同 key 两请求同时过预检）由 uk_idempotent 唯一索引兜底：
     * 后插入者抛 DuplicateKeyException → 全局异常处理器返回 409，事务回滚
     * —— 这就是「三层幂等」：预检挡串行重复，唯一索引挡并发重复，状态机挡重复支付
     */
    @Transactional
    public OrderVO create(Long userId, OrderCreateDTO dto) {
        // 1. 幂等预检
        Order existing = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getIdempotentKey, dto.getIdempotentKey()));
        if (existing != null) {
            if (!existing.getUserId().equals(userId)) {
                // key 撞车（理论上 UUID 不会）—— 保守拒绝
                throw new BusinessException(HttpStatus.CONFLICT, 40910, "幂等 key 冲突");
            }
            log.info("重复下单拦截，返回已有订单 orderNo={}", existing.getOrderNo());
            return detail(userId, existing.getId());
        }

        // 2. 原子扣库存 + 计算总额
        BigDecimal total = BigDecimal.ZERO;
        for (OrderCreateDTO.OrderItemDTO item : dto.getItems()) {
            ProductSku sku = skuMapper.selectById(item.getSkuId());
            if (sku == null) {
                throw new BusinessException("SKU 不存在: " + item.getSkuId());
            }
            int rows = skuMapper.deductStock(item.getSkuId(), item.getQuantity());
            if (rows == 0) {
                // 抛业务异常 -> @Transactional 感知到 RuntimeException -> 前面已扣的库存全部回滚
                throw new BusinessException(HttpStatus.CONFLICT, 40911,
                        "库存不足: " + sku.getSpecs() + "（剩余不足 " + item.getQuantity() + " 件）");
            }
            total = total.add(sku.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }

        // 3. 落订单
        Order order = new Order();
        order.setOrderNo(orderNoGenerator.next());
        order.setUserId(userId);
        order.setStatus(OrderStatus.CREATED.name());
        order.setTotalAmount(total);
        order.setReceiverName(dto.getReceiverName());
        order.setReceiverPhone(dto.getReceiverPhone());
        order.setReceiverAddress(dto.getReceiverAddress());
        order.setIdempotentKey(dto.getIdempotentKey());
        orderMapper.insert(order);

        // 4. 订单项（快照）
        dto.getItems().forEach(item -> {
            ProductSku sku = skuMapper.selectById(item.getSkuId());
            OrderItem oi = new OrderItem();
            oi.setOrderId(order.getId());
            oi.setSkuId(sku.getId());
            oi.setSkuSpecs(sku.getSpecs());
            oi.setPrice(sku.getPrice());
            oi.setQuantity(item.getQuantity());
            orderItemMapper.insert(oi);
        });

        // 5. 清购物车里已购的 SKU
        cartService.removeItems(userId, dto.getItems().stream()
                .map(OrderCreateDTO.OrderItemDTO::getSkuId).toList());

        log.info("订单创建 orderNo={} userId={} total={}", order.getOrderNo(), userId, total);
        return detail(userId, order.getId());
    }

    /** 订单详情（校验归属：别人的订单连 404 都不该给他看到） */
    public OrderVO detail(Long userId, Long orderId) {
        Order order = requireOwnOrder(userId, orderId);
        return toVO(order, orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)));
    }

    public Page<OrderVO> myOrders(Long userId, long page, long size) {
        Page<Order> result = orderMapper.selectPage(Page.of(page, size),
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId)
                        .orderByDesc(Order::getId));
        Page<OrderVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream()
                .map(o -> toVO(o, orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, o.getId()))))
                .toList());
        return voPage;
    }

    /** 用户取消（只能取消待支付订单） */
    @Transactional
    public void cancel(Long userId, Long orderId) {
        Order order = requireOwnOrder(userId, orderId);
        transition(order, OrderStatus.CANCELLED);
        restoreStockOf(order);
    }

    /**
     * 状态机流转：断言合法 + CAS 并发安全
     * 对外开放给其他域调用：PaymentService 调 transition(order, PAID)
     */
    @Transactional
    public void transition(Order order, OrderStatus target) {
        OrderStatus current = OrderStatus.valueOf(order.getStatus());
        if (!current.canTransitionTo(target)) {
            throw new BusinessException(HttpStatus.CONFLICT, 40912,
                    "非法状态流转: " + current + " -> " + target);
        }
        int rows = orderMapper.casUpdateStatus(order.getId(), current.name(), target.name());
        if (rows == 0) {
            // CAS 失败：扫描到 CAS 执行之间，订单被并发改变（如刚好支付成功/刚好被关单）
            throw new BusinessException(HttpStatus.CONFLICT, 40913,
                    "订单状态已被并发修改，请刷新后重试");
        }
        order.setStatus(target.name());
    }

    /** 回滚库存：取消/关单时把扣掉的库存加回去 */
    public void restoreStockOf(Order order) {
        orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, order.getId()))
                .forEach(item -> skuMapper.restoreStock(item.getSkuId(), item.getQuantity()));
    }

    private Order requireOwnOrder(Long userId, Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null || !order.getUserId().equals(userId)) {
            // 不存在和无权看同一个响应 —— 不泄露「这个订单存在但不属于你」
            throw new BusinessException(HttpStatus.NOT_FOUND, 40420, "订单不存在");
        }
        return order;
    }

    private OrderVO toVO(Order order, List<OrderItem> items) {
        OrderVO vo = new OrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setCreatedAt(order.getCreatedAt());
        vo.setItems(items.stream().map(i -> {
            OrderItemVO itemVO = new OrderItemVO();
            itemVO.setSkuId(i.getSkuId());
            itemVO.setSkuSpecs(i.getSkuSpecs());
            itemVO.setPrice(i.getPrice());
            itemVO.setQuantity(i.getQuantity());
            return itemVO;
        }).toList());
        return vo;
    }
}
