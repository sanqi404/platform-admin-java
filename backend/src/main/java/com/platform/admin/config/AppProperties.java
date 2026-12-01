package com.platform.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 全局配置项，生产环境通过环境变量、ENC 密文或 application-prod.yml 覆盖。
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String name = "管理平台";
    private String apiPrefix = "/api/v1";
    private boolean debug = true;

    // ---- JWT ----
    /** 由 profile 注入，未配置时启动失败，不在代码里留任何内置密钥。 */
    private String secretKey = "";
    private String algorithm = "HS256";
    private int accessTokenExpireMinutes = 120;
    private int refreshTokenExpireDays = 7;

    // ---- 缓存 / 会话 ----
    private int cacheTtl = 180;

    /** 为空表示使用进程内缓存；形如 redis://127.0.0.1:6379/0，支持 ENC(...) 密文。 */
    private String redisUrl = "";
    private boolean tokenBlacklistEnabled = true;

    // ---- 安全策略 ----
    private int passwordMinLength = 8;
    private int loginMaxFail = 5;
    private int loginLockMinutes = 15;

    // ---- 跨域 ----
    private List<String> corsOrigins = List.of("http://localhost:5173", "http://127.0.0.1:5173");

    // ---- 初始化账号 ----
    private String initTenantCode = "platform";
    private String initAdminUsername = "admin";
    /** 首次建库时写入的管理员口令，未配置则使用种子数据中的口令哈希。 */
    private String initAdminPassword = "";
}
