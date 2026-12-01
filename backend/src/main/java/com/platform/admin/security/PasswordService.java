package com.platform.admin.security;

import com.platform.admin.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码哈希与强度校验，采用 bcrypt（rounds=12）。
 */
@Component
@RequiredArgsConstructor
public class PasswordService {

    private final AppProperties props;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    public String hash(String raw) {
        return encoder.encode(truncate(raw));
    }

    public boolean verify(String raw, String hashed) {
        if (raw == null || hashed == null || hashed.isEmpty()) {
            return false;
        }
        try {
            return encoder.matches(truncate(raw), hashed);
        } catch (Exception e) {
            return false;
        }
    }

    /** bcrypt 只处理前 72 字节，超出截断，避免新版库抛异常 */
    private String truncate(String raw) {
        byte[] bytes = raw.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length <= 72) {
            return raw;
        }
        return new String(bytes, 0, 72, java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * 强度校验：长度 + 字母 + 数字。返回 null 表示通过，否则为提示语。
     */
    public String validateStrength(String raw) {
        if (raw == null || raw.length() < props.getPasswordMinLength()) {
            return "密码长度不得少于 " + props.getPasswordMinLength() + " 位";
        }
        boolean hasAlpha = raw.chars().anyMatch(Character::isLetter);
        boolean hasDigit = raw.chars().anyMatch(Character::isDigit);
        if (!hasAlpha) {
            return "密码必须包含字母";
        }
        if (!hasDigit) {
            return "密码必须包含数字";
        }
        return null;
    }
}
