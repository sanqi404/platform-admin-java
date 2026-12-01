package com.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

public class TenantDtos {

    @Data
    public static class TenantOut {
        private Long id;
        private String code;
        private String name;
        private String contact;
        private String phone;
        private Integer status = 1;
        private Integer maxUsers = 100;
        private LocalDateTime expireAt;
        private String remark;
    }

    @Data
    public static class TenantCreate {
        @NotBlank(message = "租户编码不能为空")
        @Size(min = 2, max = 64, message = "长度需在 2-64 之间")
        private String code;

        @NotBlank(message = "租户名称不能为空")
        @Size(min = 1, max = 128, message = "长度需在 1-128 之间")
        private String name;

        private String contact;
        private String phone;
        private Integer maxUsers = 100;
        private LocalDateTime expireAt;
        private String remark;
    }

    @Data
    public static class TenantUpdate {
        private String name;
        private String contact;
        private String phone;
        private Integer status;
        private Integer maxUsers;
        private LocalDateTime expireAt;
        private String remark;
    }
}
