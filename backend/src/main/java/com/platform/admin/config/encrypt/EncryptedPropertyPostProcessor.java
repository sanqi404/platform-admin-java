package com.platform.admin.config.encrypt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 启动早期解密配置中的 ENC(...) 值，解密结果以最高优先级注入环境。
 * <p>
 * 主密钥取值顺序：JVM 参数 -Dapp.enc.key，其次环境变量 APP_ENC_KEY。
 * 配置中不存在 ENC(...) 时不要求提供主密钥；存在但缺少密钥则终止启动，
 * 避免带着未解密的占位值继续运行。
 */
public class EncryptedPropertyPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String KEY_PROPERTY = "app.enc.key";
    private static final String KEY_ENV = "APP_ENC_KEY";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> resolved = new LinkedHashMap<>();
        String masterKey = null;
        boolean keyLoaded = false;

        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!(source instanceof EnumerablePropertySource<?> enumerable)) {
                continue;
            }
            for (String name : enumerable.getPropertyNames()) {
                String raw = environment.getProperty(name);
                if (!Encryptor.isEncrypted(raw)) {
                    continue;
                }
                if (!keyLoaded) {
                    masterKey = resolveMasterKey(environment);
                    keyLoaded = true;
                    if (masterKey == null || masterKey.isEmpty()) {
                        throw new IllegalStateException(
                                "配置项 " + name + " 为加密值，但未提供主密钥。"
                                        + "请通过 -D" + KEY_PROPERTY + "=<密钥> 或环境变量 " + KEY_ENV + " 指定。");
                    }
                }
                resolved.put(name, Encryptor.decrypt(raw, masterKey));
            }
        }

        if (!resolved.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource("decryptedConfig", resolved));
        }
    }

    private String resolveMasterKey(ConfigurableEnvironment environment) {
        String fromSystem = System.getProperty(KEY_PROPERTY);
        if (fromSystem != null && !fromSystem.isBlank()) {
            return fromSystem;
        }
        String fromEnv = System.getenv(KEY_ENV);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
