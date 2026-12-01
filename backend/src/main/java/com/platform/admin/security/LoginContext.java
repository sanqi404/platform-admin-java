package com.platform.admin.security;

import com.platform.admin.common.BizException;

/**
 * 请求级登录态上下文（ThreadLocal）。
 */
public final class LoginContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private LoginContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static LoginUser require() {
        LoginUser u = HOLDER.get();
        if (u == null) {
            throw BizException.unauthorized("未认证或登录已过期");
        }
        return u;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
