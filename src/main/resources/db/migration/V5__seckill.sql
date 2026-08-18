-- 秒杀活动。库存双轨制：
--   Redis   seckill:stock:{id}    —— 抗并发的第一道闸（Lua 原子扣）
--   DB      available_stock        —— 异步落库的第二道（Redis 过关后慢慢写，最终一致）

CREATE TABLE `seckill_activity` (
    `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `name`             VARCHAR(128)    NOT NULL COMMENT '活动名',
    `sku_id`           BIGINT UNSIGNED NOT NULL COMMENT '秒杀的商品 SKU',
    `activity_price`   DECIMAL(10,2)   NOT NULL COMMENT '秒杀价',
    `total_stock`      INT UNSIGNED    NOT NULL COMMENT '活动总库存',
    `available_stock`  INT UNSIGNED    NOT NULL COMMENT '剩余库存（Redis 扣减后异步落库）',
    `start_at`         DATETIME        NOT NULL COMMENT '开始时间',
    `end_at`           DATETIME        NOT NULL COMMENT '结束时间',
    `status`           TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1=启用 0=停用',
    `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_sku` (`sku_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='秒杀活动';
