package com.platform.admin.common;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import jakarta.annotation.PreDestroy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Redis 缓存后端（Lettuce 同步命令）。redis-url 形如 redis://127.0.0.1:6379/0。
 */
public class RedisCacheBackend implements CacheBackend {

    private final RedisClient client;
    private final StatefulRedisConnection<String, String> connection;
    private final RedisCommands<String, String> cmd;

    public RedisCacheBackend(String url) {
        RedisURI uri = RedisURI.create(url);
        if (uri.getTimeout() == null || uri.getTimeout().isZero()) {
            uri.setTimeout(Duration.ofSeconds(3));
        }
        this.client = RedisClient.create(uri);
        this.connection = client.connect();
        this.cmd = connection.sync();
    }

    public boolean ping() {
        return "PONG".equalsIgnoreCase(cmd.ping());
    }

    @Override
    public String get(String key) {
        return cmd.get(key);
    }

    @Override
    public void put(String key, String value, int ttlSeconds) {
        if (ttlSeconds > 0) {
            cmd.setex(key, ttlSeconds, value);
        } else {
            cmd.set(key, value);
        }
    }

    @Override
    public boolean exists(String key) {
        // EXISTS 返回 Long 计数，不能与 Boolean 比较，否则永远判为不存在
        return cmd.exists(key) > 0L;
    }

    @Override
    public void evict(String key) {
        cmd.del(key);
    }

    @Override
    public void evictPrefix(String prefix) {
        deleteByPattern(prefix + "*");
    }

    @Override
    public void evictSuffix(String suffix) {
        deleteByPattern("*" + suffix);
    }

    private void deleteByPattern(String pattern) {
        List<String> batch = new ArrayList<>();
        for (String key : cmd.scan(ScanArgs.Builder.matches(pattern).limit(500)).getKeys()) {
            batch.add(key);
            if (batch.size() >= 200) {
                cmd.del(batch.toArray(new String[0]));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            cmd.del(batch.toArray(new String[0]));
        }
    }

    @Override
    public void clear() {
        deleteByPattern("*");
    }

    @Override
    public long size() {
        return cmd.dbsize();
    }

    @Override
    public String backend() {
        return "redis";
    }

    @PreDestroy
    public void close() {
        try {
            connection.close();
        } catch (Exception ignored) {
            // 关闭失败不影响退出
        }
        client.shutdown();
    }
}
