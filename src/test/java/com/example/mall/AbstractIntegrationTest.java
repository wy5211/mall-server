package com.example.mall;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * mall 集成测试基类：连 mall 专属的本地 MySQL(3308)/Redis(6380)，独立测试库 mall_server_test
 * （与 im-server 的 AbstractIntegrationTest 同套路；Testcontainers 写法见那边注释，
 *  Docker Desktop 29 兼容问题解决后可无痛切换）
 *
 * order.timeout-minutes 拉到超大：测试期间不让超时关单定时任务搅局（关单有独立场景测试思路）
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3308/mall_server_test?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root",
        "spring.datasource.password=root123456",
        "spring.data.redis.host=localhost",
        "spring.data.redis.port=6380",
        "order.timeout-minutes=600000"
})
public abstract class AbstractIntegrationTest {
}
