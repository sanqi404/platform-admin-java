package com.platform.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long deptId;
    private String username;
    private String nickname;
    private String passwordHash;
    private String email;
    private String phone;
    private String avatar;
    private Integer status;
    /** 用包装类型，保证 Jackson 属性名为 is_superuser 而非 superuser */
    private Boolean isSuperuser;
    private Integer loginFailCount;
    private LocalDateTime lockedUntil;
    private LocalDateTime lastLoginAt;
    private String lastLoginIp;
}
