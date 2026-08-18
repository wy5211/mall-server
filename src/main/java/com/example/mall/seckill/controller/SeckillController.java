package com.example.mall.seckill.controller;

import com.example.mall.annotation.RateLimit;
import com.example.mall.common.Result;
import com.example.mall.seckill.dto.SeckillActivityVO;
import com.example.mall.seckill.dto.SeckillCreateDTO;
import com.example.mall.seckill.service.SeckillService;
import com.example.mall.security.CurrentUser;
import com.example.mall.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 高并发的第一道闸在最外层：每用户每秒 2 次 —— 脚本/连点在网关层就挡掉，
 * 到 Lua 的流量只剩真实用户
 */
@Tag(name = "Seckill", description = "秒杀")
@RestController
@RequestMapping("/api/seckill")
@RequiredArgsConstructor
public class SeckillController {

    private final SeckillService seckillService;

    @Operation(summary = "创建秒杀活动（含 Redis 预热）")
    @PostMapping("/activities")
    public Result<Long> createActivity(@CurrentUser LoginUser user, @Valid @RequestBody SeckillCreateDTO dto) {
        return Result.ok(seckillService.createActivity(dto));
    }

    @Operation(summary = "秒杀活动列表（含 Redis 实时余量）")
    @GetMapping("/activities")
    public Result<List<SeckillActivityVO>> listActivities() {
        return Result.ok(seckillService.listActivities());
    }

    @Operation(summary = "抢购")
    @RateLimit(key = "seckill", limit = 2, windowSeconds = 1)
    @PostMapping("/{activityId}/participate")
    public Result<String> participate(@CurrentUser LoginUser user, @PathVariable Long activityId) {
        return Result.ok(seckillService.participate(user.userId(), activityId));
    }
}
