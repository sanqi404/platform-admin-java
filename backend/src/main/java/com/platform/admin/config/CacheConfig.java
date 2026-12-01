package com.platform.admin.config;

import com.platform.admin.common.CacheBackend;
import com.platform.admin.common.MemoryCacheBackend;
import com.platform.admin.common.RedisCacheBackend;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 缓存后端选择：配置了 app.redis-url 就接 Redis，连不上或未配置则退回进程内缓存。
 * 降级而不是启动失败，保证单机开发不装 Redis 也能跑。
 */
@Slf4j
@Configuration
public class CacheConfig {

    @Bean
    public CacheBackend cacheBackend(AppProperties props) {
        String url = props.getRedisUrl();
        if (url != null && !url.isBlank()) {
            try {
                RedisCacheBackend redis = new RedisCacheBackend(url.trim());
                if (redis.ping()) {
                    log.info("缓存后端：Redis（{}）", url.trim());
                    return redis;
                }
                log.warn("Redis 未响应，退回进程内缓存");
                redis.close();
            } catch (Exception e) {
                log.warn("Redis 连接失败（{}），退回进程内缓存：{}", url.trim(), e.getMessage());
            }
        } else {
            log.info("缓存后端：进程内内存（未配置 redis-url）");
        }
        return new MemoryCacheBackend();
    }
}
