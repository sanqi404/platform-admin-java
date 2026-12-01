package com.platform.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_login_log")
public class LoginLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long userId;
    private String username;
    /** login / logout */
    private String loginType;
    private Integer status;
    private String failReason;
    private String ip;
    private String ipRegion;
    private String userAgent;
    private String os;
    private String browser;
    private String device;
    private LocalDateTime loginAt;
}
