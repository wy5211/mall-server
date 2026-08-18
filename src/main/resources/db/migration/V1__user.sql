-- 用户表（带软删，一步到位 —— im-server 分了 V1/V2 两步，这里直接合并，进化了）
CREATE TABLE `user` (
    `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `username`   VARCHAR(32)      NOT NULL COMMENT '登录账号',
    `password`   VARCHAR(100)     NOT NULL COMMENT 'BCrypt 加密后的密码',
    `nickname`   VARCHAR(64)      NOT NULL COMMENT '昵称',
    `avatar`     VARCHAR(255)     DEFAULT NULL COMMENT '头像 URL',
    `deleted`    TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '软删标记 0=正常 1=已删除',
    `created_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_deleted` (`deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户表';
