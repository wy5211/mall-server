-- 商品域：SPU（标准产品单元）/ SKU（库存单元）双表 —— 电商建模的经典起点
-- SPU = iPhone 15（一个商品）；SKU = iPhone 15 黑色 256G（一个可购买规格，价格库存挂在 SKU 上）

CREATE TABLE `product_spu` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `name`        VARCHAR(128)    NOT NULL COMMENT '商品名',
    `category`    VARCHAR(32)     NOT NULL COMMENT '分类（教学简化：字符串而非分类表）',
    `description` VARCHAR(1024)   DEFAULT NULL COMMENT '描述',
    `status`      TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1=上架 0=下架',
    `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_category_status` (`category`, `status`),
    KEY `idx_name` (`name`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='商品 SPU';

CREATE TABLE `product_sku` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `spu_id`     BIGINT UNSIGNED NOT NULL COMMENT '所属 SPU',
    `specs`      VARCHAR(128)    NOT NULL COMMENT '规格组合（教学简化单字段: 颜色:黑;尺码:L）',
    `price`      DECIMAL(10,2)   NOT NULL COMMENT '售价 —— 金额永远 DECIMAL，float/double 会丢精度',
    `stock`      INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '库存',
    `version`    INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_spu` (`spu_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='商品 SKU';
