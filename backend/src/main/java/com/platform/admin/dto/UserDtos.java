package com.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class UserDtos {

    @Data
    public static class RoleBrief {
        private Long id;
        private String code;
        private String name;
    }

    @Data
    public static class UserOut {
        private Long id;
        private Long tenantId;
        private Long deptId;
        private String username;
        private String nickname = "";
        private String email;
        private String phone;
        private String avatar;
        private Integer status = 1;
        private Boolean isSuperuser = false;
        private LocalDateTime lastLoginAt;
        private List<RoleBrief> roles = new ArrayList<>();
    }

    @Data
    public static class UserCreate {
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 64, message = "长度需在 3-64 之间")
        private String username;

        @NotBlank(message = "密码不能为空")
        private String password;

        private String nickname = "";
        private String email;
        private String phone;
        private Long deptId;
        private Integer status = 1;
        private List<Long> roleIds = new ArrayList<>();
    }

    @Data
    public static class UserUpdate {
        private String nickname;
        private String email;
        private String phone;
        private Long deptId;
        private Integer status;
        private List<Long> roleIds;
    }

    @Data
    public static class PasswordResetIn {
        @NotBlank(message = "新密码不能为空")
        private String newPassword;
    }
}
