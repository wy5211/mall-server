package com.example.mall;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 与 im-server 的差异：多了两个开关
 *
 * @EnableScheduling  定时任务（超时关单扫描）—— IM 不需要，电商的核心机制
 * @EnableAsync       异步方法（延迟双删、秒杀异步落库）—— @Async 注解的总开关
 */
@SpringBootApplication
@EnableCaching
@EnableScheduling
@EnableAsync
public class MallApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallApplication.class, args);
    }
}
