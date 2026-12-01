package com.platform.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String actionLabel;
    private String method;
    private String path;
    private String query;
    private String target;
    private String params;
    private Integer statusCode;
    private Boolean success;
    private String errorMsg;
    private Integer durationMs;
    private String ip;
    private String ipRegion;
    private String os;
    private String browser;
    private String device;
    private String userAgent;
    private LocalDateTime createdAt;
}
