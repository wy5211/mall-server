# mall-server

电商后端 —— 学习项目 #2。与 [im-server](../im-server) 同一基座、不同战场：
IM 教「三层架构 + 实时推送」，本项目教「**并发一致性 + 状态流转**」。

## 验收结果（全部测试绿）

| 测试 | 场景 | 断言 |
|---|---|---|
| ConcurrentOrderTest | 200 线程抢 100 件（普通下单） | 成功恰好 100 单、库存恰好 0、不超卖不少卖 |
| SeckillConcurrentTest | 200 人抢 50 件（秒杀） | 中签恰好 50、Redis/DB 双清零、无重复中签 |
| MallFlowE2ETest | HTTP 全链路 | 注册→建品→加购→下单→幂等重测→支付回调→重复回调幂等→状态机拒非法流转 |

## 技术栈

同 im-server 基座（Spring Boot 3.5 + MyBatis-Plus + MySQL + Flyway + Redis + JWT + Docker），增量：

- **Redisson 4.7**：分布式锁（⚠️ 3.x 老版与 Boot 3.5 的 Spring Data Redis 不兼容，pExpire 无限递归——真实踩坑记录见 pom 注释）
- **Lua 脚本**：Redis 端原子秒杀（时间窗+防重+扣减五合一）
- **@Scheduled / @Async**：超时关单、延迟双删、秒杀异步落库

## 与 im-server 的核心差异（对照学习清单）

| 维度 | im-server | mall-server |
|---|---|---|
| 分包 | 按层（controller/service/mapper） | **按业务域**（product/cart/order/payment/seckill/user） |
| 并发 | 发号器行锁 | **条件 UPDATE 扣库存** + CAS 状态流转 + Lua 原子 + Redisson 锁 |
| 幂等 | 唯一索引兜底 | **三层**：幂等 key 预检 + 唯一索引 + 状态机约束 |
| 状态 | 好友申请简单状态机 | **完整订单状态机**（流转表 + CAS + 拒绝非法流转） |
| Redis | 加速器（缓存/在线态/限流） | **业务库**（购物车主存储、秒杀库存、订单号发号） |
| 缓存一致性 | @Cacheable/@CacheEvict | **延迟双删**（@Async 独立 Bean，代理坑见 ProductCacheManager） |
| 定时任务 | 无 | **超时关单**（@Scheduled + CAS 防并发误关） |
| 安全 | 全接口登录 | **按 HttpMethod 放行**（逛免登录交易登录）+ HMAC 验签 + 防重放 |

## 快速开始

```bash
docker compose up -d mysql redis    # 3308/6380，与 im-server 隔离
./mvnw spring-boot:run              # 9091
# Swagger: http://localhost:9091/swagger-ui.html

# 测试（先起 docker 依赖）
./mvnw test -Dtest='ConcurrentOrderTest,SeckillConcurrentTest,MallFlowE2ETest'

# 一键容器化
docker compose up --build app
```

## API 一览

公开：`POST /api/auth/*`、`GET /api/products/**`、`GET /api/seckill/activities`、`POST /api/payments/callback`（验签保护）；其余需 Bearer token。

| 模块 | 接口 |
|---|---|
| 商品 | `POST /api/products`、`GET /api/products/{id}`（缓存）、`GET /api/products?keyword=&category=`、`PUT /api/products/{id}`（延迟双删） |
| 购物车 | `POST /api/cart/items`、`PUT /api/cart/items/{skuId}`、`DELETE /api/cart/items/{skuId}`、`GET /api/cart`、`DELETE /api/cart` |
| 订单 | `POST /api/orders`（幂等+限流）、`GET /api/orders/{id}`、`GET /api/orders`、`POST /api/orders/{id}/cancel` |
| 支付 | `POST /api/payments/{orderNo}`（创建收银台参数）、`POST /api/payments/callback`（HMAC 验签+防重放+幂等） |
| 秒杀 | `POST /api/seckill/activities`（含预热）、`GET /api/seckill/activities`（实时余量）、`POST /api/seckill/{id}/participate`（限流+Lua） |

## 值得重读的代码

1. `product/mapper/ProductSkuMapper` —— 两条原子 UPDATE，防超卖的基石
2. `order/OrderStatus` —— 流转表状态机
3. `order/service/OrderService.create` —— 多表事务 + 三层幂等
4. `order/OrderTimeoutCloser` —— @Scheduled + CAS 的超时关单
5. `payment/service/PaymentService` —— 验签/防重放/幂等三板斧（BigDecimal compareTo 陷阱也在）
6. `seckill/SeckillScripts` + `service/SeckillService` —— Lua 原子 + Redisson 锁 + 异步落库
7. `product/ProductCacheManager` —— 延迟双删 + @Async 代理坑

## 阶段进度

- [x] Phase 0 骨架（按业务域分包，基座复刻自 im-server）
- [x] Phase 1 商品（SPU/SKU + 缓存 + 延迟双删）
- [x] Phase 2 认证 + 购物车（Redis 主存储）
- [x] Phase 3 订单（状态机 + 幂等 + 超时关单）
- [x] Phase 4 支付（验签 + 防重放 + 回调幂等）
- [x] Phase 5 秒杀（Lua + Redisson + 异步落库）
- [x] Phase 6 并发压测验证 + 部署
