package com.platform.admin.dto;

import com.platform.admin.entity.User;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证相关 DTO，字段名由全局 Jackson 策略序列化为 snake_case。
 */
public class AuthDtos {

    @Data
    public static class LoginIn {
        private String username;
        private String password;
        private String tenantCode = "platform";
    }

    @Data
    public static class TokenOut {
        private String accessToken;
        private String refreshToken;
        private String tokenType = "Bearer";
        private int expiresIn;
    }

    @Data
    public static class RefreshIn {
        private String refreshToken;
    }

    @Data
    public static class ChangePasswordIn {
        private String oldPassword;
        private String newPassword;
    }

    /** 登录态聚合：用户 + 租户 + 角色码 + 权限码 + 菜单树 + 数据范围 */
    @Data
    public static class ProfileOut {
        private UserDtos.UserOut user;
        private Map<String, Object> tenant = new LinkedHashMap<>();
        private List<String> roles = new ArrayList<>();
        private List<String> permissions = new ArrayList<>();
        private List<MenuDtos.MenuOut> menus = new ArrayList<>();
        private Integer dataScope = 1;
    }
}
