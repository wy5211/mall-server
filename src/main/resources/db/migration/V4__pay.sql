-- 支付流水。幂等核心：uk_pay_no —— 第三方回调必然重复投递（网络重试），
-- 「最多处理一次」靠唯一索引保证

CREATE TABLE `pay_log` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `pay_no`     VARCHAR(64)     NOT NULL COMMENT '支付单号（我方生成，关联第三方交易）',
    `order_no`   VARCHAR(40)     NOT NULL COMMENT '业务订单号',
    `user_id`    BIGINT UNSIGNED NOT NULL,
    `amount`     DECIMAL(10,2)   NOT NULL COMMENT '支付金额',
    `status`     VARCHAR(16)     NOT NULL COMMENT 'SUCCESS/FAIL',
    `fail_reason` VARCHAR(255)   DEFAULT NULL,
    `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_pay_no` (`pay_no`),
    KEY `idx_order` (`order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='支付流水';
