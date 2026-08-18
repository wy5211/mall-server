package com.example.mall.seckill;

/**
 * 秒杀 Lua 脚本 —— 整个项目并发技术的制高点
 *
 * 为什么必须 Lua？秒杀的判断链有 5 步（时间窗/防重复/查库存/扣减/记录），
 * 用 Java + Redis 命令一步步执行，命令之间会插进别人的命令（竞态）——
 * 同一用户绕过防重复、库存被扣成负数，都是这么发生的。
 * Lua 脚本在 Redis 内「单线程原子执行」，5 步变成不可分割的 1 步。
 *
 * 返回码约定：1=抢购成功 0=售罄 -1=活动不存在/未预热 -2=未开始 -3=已结束 -4=重复参与
 */
public final class SeckillScripts {

    private SeckillScripts() {
    }

    /**
     * KEYS[1] 库存 String          seckill:stock:{id}
     * KEYS[2] 已购用户 Set         seckill:bought:{id}
     * KEYS[3] 活动信息 Hash        seckill:info:{id}（start_ts / end_ts，秒级时间戳）
     * ARGV[1] userId
     */
    public static final String PARTICIPATE = """
            local info = redis.call('HGETALL', KEYS[3])
            if #info == 0 then return -1 end
            local startTs = nil
            local endTs = nil
            for i = 1, #info, 2 do
              if info[i] == 'start_ts' then startTs = tonumber(info[i + 1]) end
              if info[i] == 'end_ts' then endTs = tonumber(info[i + 1]) end
            end
            local now = tonumber(redis.call('TIME')[1])
            if now < startTs then return -2 end
            if now > endTs then return -3 end
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return -4 end
            local stock = tonumber(redis.call('GET', KEYS[1]))
            if stock == nil then return -1 end
            if stock <= 0 then return 0 end
            redis.call('DECR', KEYS[1])
            redis.call('SADD', KEYS[2], ARGV[1])
            return 1
            """;
}
