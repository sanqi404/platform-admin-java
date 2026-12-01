package com.platform.admin.config;

import com.platform.admin.security.PasswordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * 首次启动建表并写入种子数据；已存在 sys_user 表时直接跳过，不覆盖线上数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final DataSource dataSource;
    private final AppProperties props;
    private final PasswordService passwordService;

    /** 配置了初始口令时，用其覆盖种子数据里的管理员口令。 */
    private void applyInitialPassword(Connection conn) throws Exception {
        String raw = props.getInitAdminPassword();
        if (raw == null || raw.isBlank()) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE sys_user SET password_hash = ?, updated_at = datetime('now','localtime') WHERE username = ?")) {
            ps.setString(1, passwordService.hash(raw));
            ps.setString(2, props.getInitAdminUsername());
            int rows = ps.executeUpdate();
            log.info("已按配置重置管理员初始口令，影响 {} 行", rows);
        }
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        File dataDir = new File("data");
        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }
        try (Connection conn = dataSource.getConnection()) {
            boolean sqlite = conn.getMetaData().getDatabaseProductName().toLowerCase().contains("sqlite");
            if (!sqlite) {
                log.info("非 SQLite 数据源，跳过自动建库；请先导入 sql/ 目录下对应方言的脚本");
                return;
            }
            boolean exists;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT COUNT(1) FROM sqlite_master WHERE type='table' AND name='sys_user'")) {
                exists = rs.next() && rs.getInt(1) > 0;
            }
            if (exists) {
                return;
            }
            log.info("初始化数据库结构…");
            ScriptUtils.executeSqlScript(conn, new ClassPathResource("db/schema-sqlite.sql"));
            log.info("写入种子数据…");
            ScriptUtils.executeSqlScript(conn, new ClassPathResource("db/seed-sqlite.sql"));
            applyInitialPassword(conn);
            log.info("数据库初始化完成，管理员账号：{}。若已配置 app.init-admin-password 则已按其设置口令，"
                    + "否则使用种子数据中的口令哈希，请尽快登录后修改。", props.getInitAdminUsername());
        }
    }
}
