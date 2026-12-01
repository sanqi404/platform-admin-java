package com.platform.admin.security;

import com.platform.admin.common.BizException;
import com.platform.admin.entity.User;
import lombok.Data;

/**
 * 当前登录用户上下文。
 */
@Data
public class LoginUser {

    private Long userId;
    private Long tenantId;
    private String username;
    private String sid;
    private User user;

    /** 权限码集合：命中 *:*:* 视为超管 */
    private java.util.Set<String> permissions = new java.util.HashSet<>();
    private java.util.List<String> roles = new java.util.ArrayList<>();
    private Integer dataScope = 1;

    public boolean hasPermission(String code) {
        return permissions.contains("*:*:*") || permissions.contains(code);
    }

    public void requirePermission(String... codes) {
        if (permissions.contains("*:*:*")) {
            return;
        }
        for (String c : codes) {
            if (permissions.contains(c)) {
                return;
            }
        }
        throw BizException.forbidden("无操作权限，需要：" + String.join(" 或 ", codes));
    }

    public boolean isSuperuser() {
        return Boolean.TRUE.equals(user != null && user.getIsSuperuser());
    }
}
