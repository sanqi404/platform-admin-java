package com.platform.admin.config.encrypt;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 配置密文生成工具。
 * <p>
 * 用法：java -cp target/classes com.platform.admin.config.encrypt.EncTool &lt;主密钥&gt; &lt;明文&gt;
 * 未提供明文时进入交互式输入，便于避免明文留在 shell 历史里。
 */
public final class EncTool {

    private EncTool() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("用法：EncTool <主密钥> [明文]");
            System.exit(2);
        }
        String key = args[0];
        String plain = args.length >= 2 ? args[1] : readLine();
        if (plain == null || plain.isEmpty()) {
            System.err.println("明文不能为空");
            System.exit(2);
        }
        String cipher = Encryptor.encrypt(plain, key);
        System.out.println(cipher);
        String roundTrip = Encryptor.decrypt(cipher, key);
        if (!plain.equals(roundTrip)) {
            System.err.println("自校验失败：解密结果与原文不一致");
            System.exit(1);
        }
        System.err.println("自校验通过");
    }

    private static String readLine() throws Exception {
        System.err.print("请输入明文：");
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        return reader.readLine();
    }
}
