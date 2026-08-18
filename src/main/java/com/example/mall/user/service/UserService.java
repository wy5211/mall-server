package com.example.mall.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mall.common.BusinessException;
import com.example.mall.user.dto.UserCreateDTO;
import com.example.mall.user.dto.UserUpdateDTO;
import com.example.mall.user.dto.UserVO;
import com.example.mall.user.entity.User;
import com.example.mall.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 业务层 ≈ users.service.ts
 *
 * @Service ≈ @Injectable() —— 注册进容器，可被 Controller 构造器注入
 * @RequiredArgsConstructor ≈ Lombok 为所有 final 字段生成构造器，
 *   于是下面的注入等价于 NestJS 的
 *   constructor(private readonly userMapper: UserMapper) {}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;   // Phase 2 引入：BCrypt 实现，容器里的 Bean

    /** 创建用户 ≈ this.prisma.user.create({ data }) */
    @Transactional
    public Long create(UserCreateDTO dto) {
        User user = new User();
        user.setUsername(dto.getUsername());
        // BCrypt：自带随机盐的慢哈希。同一个密码每次加密结果都不同，
        // 校验只能用 matches() 而不能比对字符串 —— 对照 bcrypt.hash/bcrypt.compare
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname());

        userMapper.insert(user);               // 插入后自增 id 自动回填到 user.id（同 Prisma）
        log.info("用户创建成功 id={} username={}", user.getId(), user.getUsername());
        return user.getId();
    }

    /** 查询单个 ≈ findUnique + 查不到抛业务异常（404） */
    public UserVO getById(Long id) {
        User user = requireUser(id);
        return toVO(user);
    }

    /**
     * 分页 + 模糊搜索 ≈ prisma.user.findMany({ where: { nickname: { contains } }, skip, take })
     *
     * LambdaQueryWrapper 是 MyBatis-Plus 的「条件构造器」：
     *   User::getNickname 是方法引用（≈ TS 里传字符串 'nickname'，但编译期类型安全，
     *   重命名字段时这里会编译报错而不是运行时炸）
     * Page<User> 里 records/total/size/current 就是前端熟悉的那套分页字段
     */
    public Page<UserVO> page(long page, long size, String nickname) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .like(nickname != null && !nickname.isBlank(), User::getNickname, nickname)  // 条件为 false 时这个 like 不拼进 SQL
                .orderByDesc(User::getId);
        Page<User> result = userMapper.selectPage(Page.of(page, size), wrapper);
        // 把 Page<User> 转成 Page<UserVO>（records 逐个 toVO）
        Page<UserVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(this::toVO).toList());
        return voPage;
    }

    /**
     * 更新 ≈ prisma.user.update({ where: { id }, data })
     * updateById 默认只更新非 null 字段（partial update），null = 不动它 —— 和 Prisma 一致
     */
    @Transactional
    public UserVO update(Long id, UserUpdateDTO dto) {
        requireUser(id);   // 保证 404 语义：更新不存在的用户应该报错而不是静默 0 行
        User user = new User();
        user.setId(id);
        user.setNickname(dto.getNickname());
        user.setAvatar(dto.getAvatar());
        userMapper.updateById(user);
        return getById(id);
    }

    /**
     * 删除 ≈ prisma.user.delete()，但因为 Entity 上有 @TableLogic，
     * 实际执行的是 UPDATE user SET deleted=1 —— 数据还在，可审计可恢复
     */
    @Transactional
    public void delete(Long id) {
        requireUser(id);
        userMapper.deleteById(id);
    }

    /** 查不到就抛 404 —— Service 层的「守门员」，多个方法复用 */
    private User requireUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, 40401, "用户不存在");
        }
        return user;
    }

    /** Entity -> VO：字段白名单转换，password 永远不出去 */
    private UserVO toVO(User user) {
        // 公司里常见一行 BeanUtils.copyProperties(user, vo)（按同名字段拷贝），
        // 但显式手写更安全可控 —— 等习惯了再偷懒 :)
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setCreatedAt(user.getCreatedAt());
        return vo;
    }
}
