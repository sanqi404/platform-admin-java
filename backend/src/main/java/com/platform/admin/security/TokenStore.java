package com.platform.admin.security;

import com.platform.admin.common.CacheBackend;
import com.platform.admin.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * access token 黑名单。
 * <p>
 * JWT 无状态，签发后服务端无法提前作废；登出、改密后旧 token 在过期前仍然可用，
 * 只能靠黑名单拦截。jti / sid 写入缓存后端，TTL 取 token 剩余有效期，到期自动清理。
 * <p>
 * 配置 app.redis-url 时多副本共享；未配置时只对本进程生效（重启清空）。
 */
@Component
@RequiredArgsConstructor
public class TokenStore {

    /** 单 token 拉黑。 */
    private static final String PREFIX = "rbac:bl:";
    /** 整会话拉黑（access + refresh 一起废掉）。 */
    private static final String SESSION_PREFIX = "rbac:bl:sid:";

    private final AppProperties props;
    private final CacheBackend cache;

    public boolean enabled() {
        return props.isTokenBlacklistEnabled();
    }

    /** 拉黑单个 token，TTL 取 token 剩余有效期。 */
    public boolean revokeToken(String jti, int ttlSeconds) {
        if (!enabled() || jti == null || jti.isBlank()) {
            return false;
        }
        cache.put(PREFIX + jti, "1", Math.max(ttlSeconds, 1));
        return true;
    }

    public boolean isRevoked(String jti) {
        if (!enabled() || jti == null || jti.isBlank()) {
            return false;
        }
        return cache.exists(PREFIX + jti);
    }

    /** 按会话 ID 拉黑，TTL 默认覆盖 refresh 有效期。 */
    public boolean revokeSession(String sid) {
        return revokeSession(sid, props.getRefreshTokenExpireDays() * 86400);
    }

    public boolean revokeSession(String sid, int ttlSeconds) {
        if (!enabled() || sid == null || sid.isBlank()) {
            return false;
        }
        cache.put(SESSION_PREFIX + sid, "1", Math.max(ttlSeconds, 1));
        return true;
    }

    public boolean isSessionRevoked(String sid) {
        if (!enabled() || sid == null || sid.isBlank()) {
            return false;
        }
        return cache.exists(SESSION_PREFIX + sid);
    }

    /** long 重载：调用方用 Duration/毫秒算出的是 long，避免到处强转。 */
    public boolean revokeToken(String jti, long ttlSeconds) {
        return revokeToken(jti, clamp(ttlSeconds));
    }

    public boolean revokeSession(String sid, long ttlSeconds) {
        return revokeSession(sid, clamp(ttlSeconds));
    }

    private static int clamp(long v) {
        if (v <= 0) {
            return 1;
        }
        return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
    }
}
