-- 订单域。表名 orders（order 是 SQL 保留字，同 chat_group 的教训）
-- 三个关键设计：
--   1. order_no 趋势递增业务号 —— 对外暴露，自增 id 会被爬虫算出你的日单量
--   2. idempotent_key 唯一索引 —— 防重复下单的数据库最后防线
--   3. idx_timeout(status, created_at) —— 超时关单扫描走这个联合索引，别全表扫

CREATE TABLE `orders` (
    `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `order_no`         VARCHAR(40)     NOT NULL COMMENT '对外订单号（趋势递增）',
    `user_id`          BIGINT UNSIGNED NOT NULL,
    `status`           VARCHAR(16)     NOT NULL DEFAULT 'CREATED' COMMENT '订单状态机',
    `total_amount`     DECIMAL(10,2)   NOT NULL COMMENT '总金额',
    `receiver_name`    VARCHAR(64)     NOT NULL COMMENT '收货人（快照，不关联地址簿）',
    `receiver_phone`   VARCHAR(20)     NOT NULL,
    `receiver_address` VARCHAR(255)    NOT NULL,
    `idempotent_key`   VARCHAR(64)     NOT NULL COMMENT '防重 key（前端生成 UUID，一次提交一个）',
    `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    UNIQUE KEY `uk_idempotent` (`idempotent_key`),
    KEY `idx_user` (`user_id`, `id`),
    KEY `idx_timeout` (`status`, `created_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='订单';

CREATE TABLE `order_item` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `order_id`   BIGINT UNSIGNED NOT NULL,
    `sku_id`     BIGINT UNSIGNED NOT NULL,
    `sku_specs`  VARCHAR(128)    NOT NULL COMMENT '规格快照',
    `price`      DECIMAL(10,2)   NOT NULL COMMENT '成交价快照 —— 下单后改价不影响历史订单',
    `quantity`   INT UNSIGNED    NOT NULL,
    `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_order` (`order_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='订单项（价格/规格快照）';
