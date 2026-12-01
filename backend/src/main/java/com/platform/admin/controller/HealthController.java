package com.platform.admin.controller;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.platform.admin.common.ApiResponse;
import com.platform.admin.common.CacheBackend;

/**
 * 运行状态探测：给容器编排与监控探活用，只回数据库与缓存后端类型，不暴露连接串等配置。
 * WebConfig 已把 /health 放进免鉴权白名单，AuditLogFilter 也不记录该路径。
 */
@RestController
public class HealthController {

    private final DataSource dataSource;
    private final CacheBackend cacheBackend;

    public HealthController(DataSource dataSource, CacheBackend cacheBackend) {
        this.dataSource = dataSource;
        this.cacheBackend = cacheBackend;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("db", probeDb());
        body.put("cache", cacheBackend.backend());
        return ApiResponse.ok(body);
    }

    /** 取一条连接读库名，取不到就报 down，便于探针判断依赖是否就绪。 */
    private String probeDb() {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            return product == null || product.isEmpty()
                ? "up"
                : product.toLowerCase().replace(' ', '-');
        } catch (Exception e) {
            return "down";
        }
    }
}
