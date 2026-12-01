package com.platform.admin.common;

/**
 * 缓存后端抽象：配置 app.redis-url 走 Redis，否则退回进程内实现。
 * 权限缓存与 token 黑名单共用同一后端，多实例部署时两者都必须跨副本可见。
 */
public interface CacheBackend {

    String get(String key);

    void put(String key, String value, int ttlSeconds);

    boolean exists(String key);

    void evict(String key);

    void evictPrefix(String prefix);

    void evictSuffix(String suffix);

    void clear();

    long size();

    /** 后端标识，用于健康检查与启动日志（memory / redis）。 */
    String backend();
}
