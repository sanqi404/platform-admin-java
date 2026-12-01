package com.platform.admin.config.encrypt;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 配置项加解密：AES/GCM/NoPadding，密文以 ENC(...) 包裹。
 * <p>
 * 密钥文本经 SHA-256 派生为 256 位密钥，不用长度约束。
 * 密文结构为 Base64(12 字节 IV || 密文 || 16 字节认证标签)。
 */
public final class Encryptor {

    public static final String PREFIX = "ENC(";
    public static final String SUFFIX = ")";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Encryptor() {
    }

    /** 判断配置值是否为密文形态。 */
    public static boolean isEncrypted(String value) {
        if (value == null) {
            return false;
        }
        String v = value.trim();
        return v.startsWith(PREFIX) && v.endsWith(SUFFIX);
    }

    /** 加密明文，返回形如 ENC(xxx) 的字符串。 */
    public static String encrypt(String plaintext, String keyText) {
        if (plaintext == null) {
            throw new IllegalArgumentException("待加密内容不能为空");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(keyText), new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(cipherText, 0, payload, iv.length, cipherText.length);
            return PREFIX + Base64.getEncoder().encodeToString(payload) + SUFFIX;
        } catch (Exception e) {
            throw new IllegalStateException("配置项加密失败：" + e.getMessage(), e);
        }
    }

    /** 解密 ENC(xxx)，输入非密文时原样返回。 */
    public static String decrypt(String value, String keyText) {
        if (!isEncrypted(value)) {
            return value;
        }
        String body = value.trim();
        body = body.substring(PREFIX.length(), body.length() - SUFFIX.length()).trim();
        try {
            byte[] payload = Base64.getDecoder().decode(body);
            if (payload.length <= IV_LENGTH) {
                throw new IllegalArgumentException("密文长度不足");
            }
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(keyText), new GCMParameterSpec(TAG_BITS, iv));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("配置项解密失败，请检查主密钥是否与加密时一致：" + e.getMessage(), e);
        }
    }

    private static SecretKeySpec deriveKey(String keyText) throws Exception {
        if (keyText == null || keyText.isEmpty()) {
            throw new IllegalArgumentException("缺少主密钥");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(keyText.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }
}
