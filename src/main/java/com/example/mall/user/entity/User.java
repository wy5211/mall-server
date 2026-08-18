package com.example.mall.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 实体类 ≈ schema.prisma 里的 model User
 *
 * @TableName("user")  映射到哪张表（省略时默认类名小写 = user，这里显式写出更清晰）
 * @TableId(type=AUTO) 主键用数据库自增（≈ Prisma 的 @default(autoincrement())）
 * @Data               Lombok：编译期生成 getter/setter/toString/equals/hashCode
 *
 * 对照 Prisma：列名映射靠 map-underscore-to-camel-case（application.yml 里已开）
 *   数据库 created_at  <->  这里 createdAt，自动互转
 */
@Data
@TableName("user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** 明文存储 —— 故意留的技术债，Phase 2 换成 BCrypt（真实项目就是这么演进的） */
    private String password;

    private String nickname;

    private String avatar;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 软删标记 ≈ Prisma schema 里的 deleted DateTime?（逻辑删除）
     * @TableLogic 让 MyBatis-Plus 自动改写所有查询（拼 WHERE deleted=0）
     * 和删除（DELETE 变 UPDATE SET deleted=1），业务代码无感知。
     */
    @TableLogic
    private Integer deleted;
}
