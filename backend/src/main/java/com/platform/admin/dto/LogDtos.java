package com.platform.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

public class LogDtos {

    @Data
    public static class LoginLogOut {
        private Long id;
        private Long tenantId;
        private Long userId;
        private String username;
        private String loginType;
        private Integer status;
        private String failReason;
        private String ip;
        private String ipRegion;
        private String os;
        private String browser;
        private String device;
        private String userAgent;
        private LocalDateTime loginAt;
    }

    @Data
    public static class OperationLogOut {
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

    /** 按时间清理日志：只保留 before 之后的记录 */
    @Data
    public static class LogCleanIn {
        @NotNull(message = "before 不能为空")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime before;
    }
}
