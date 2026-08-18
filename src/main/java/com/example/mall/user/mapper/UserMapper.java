package com.example.mall.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mall.user.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * 数据访问层 ≈ prisma.user 这个「模型代理」
 *
 * 一个字都不用写：继承 BaseMapper<User> 后，insert / selectById / selectList /
 * updateById / deleteById 等方法全部白嫖 —— 相当于 Prisma Client 帮你生成的
 * prisma.user.create / findUnique / findMany / update / delete。
 *
 * @Mapper 让 MyBatis 在启动时为这个接口生成实现类并注册进 Spring 容器
 * （接口没有实现类却有 Bean —— 动态代理，和 NestJS 里依赖注入 token 一个思路）
 *
 * 复杂 SQL 才需要自己写：注解 @Select("...") 直接写在方法上，或 XML 文件 —— 后面用到再学。
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
