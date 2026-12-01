package com.platform.admin.security;

import com.platform.admin.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * JWT 签发与校验。
 * 载荷字段：sub(str user_id) / type(access|refresh) / iat / exp / jti / tenant_id / sid
 */
@Component
@RequiredArgsConstructor
public class JwtService {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final AppProperties props;

    /** 启动即校验密钥，避免配置问题拖到首次登录才暴露。 */
    @PostConstruct
    void checkSecretKey() {
        key();
    }

    private SecretKey key() {
        String secret = props.getSecretKey();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "未配置 app.secret-key，请通过环境变量 APP_SECRET_KEY、ENC 密文或 application-prod.yml 注入");
        }
        // HS256 要求密钥不少于 256 bit
        byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
        if (raw.length < 32) {
            throw new IllegalStateException(
                    "app.secret-key 长度不足 32 字节（当前 " + raw.length + " 字节），无法用于 HS256 签名");
        }
        return Keys.hmacShaKeyFor(raw);
    }

    private String create(String subject, String type, long ttlSeconds, long tenantId, String sid) {
        Instant now = Instant.now();
        Map<String, Object> claims = new HashMap<>();
        claims.put("type", type);
        claims.put("tenant_id", tenantId);
        claims.put("sid", sid);
        return Jwts.builder()
                .setSubject(subject)
                .setId(UUID.randomUUID().toString().replace("-", ""))
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plusSeconds(ttlSeconds)))
                .addClaims(claims)
                .signWith(key())
                .compact();
    }

    public String createAccessToken(String subject, long tenantId, String sid) {
        return create(subject, TYPE_ACCESS, props.getAccessTokenExpireMinutes() * 60L, tenantId, sid);
    }

    public String createRefreshToken(String subject, long tenantId, String sid) {
        return create(subject, TYPE_REFRESH, props.getRefreshTokenExpireDays() * 86400L, tenantId, sid);
    }

    /**
     * 校验并解析 token；类型不匹配或过期抛 JwtException。
     */
    public Claims decode(String token, String expectType) {
        Claims claims = Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Object type = claims.get("type");
        if (expectType != null && !expectType.equals(type)) {
            throw new JwtException("token 类型不匹配");
        }
        return claims;
    }

    public long tenantIdOf(Claims claims) {
        Object v = claims.get("tenant_id");
        return v == null ? 0L : Long.parseLong(String.valueOf(v));
    }

    public long userIdOf(Claims claims) {
        return Long.parseLong(claims.getSubject());
    }

    public String jtiOf(Claims claims) {
        return claims.getId();
    }

    public String sidOf(Claims claims) {
        Object v = claims.get("sid");
        return v == null ? null : String.valueOf(v);
    }

    /** 剩余有效期（秒），用于黑名单 TTL */
    public long remainingSeconds(Claims claims) {
        Date exp = claims.getExpiration();
        if (exp == null) {
            return props.getAccessTokenExpireMinutes() * 60L;
        }
        long left = (exp.getTime() - System.currentTimeMillis()) / 1000;
        return Math.max(left, 1);
    }
}
