package com.platform.admin.common;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内带 TTL 的简易缓存。
 * 未配置 Redis 时的进程内默认实现。
 */
public class GenericCache<V> {

    private record Entry<V>(V value, long expireAt) {
    }

    private final Map<String, Entry<V>> store = new ConcurrentHashMap<>();

    public V get(String key) {
        Entry<V> e = store.get(key);
        if (e == null) {
            return null;
        }
        if (e.expireAt() < System.currentTimeMillis()) {
            store.remove(key);
            return null;
        }
        return e.value();
    }

    public void put(String key, V value, long ttlSeconds) {
        store.put(key, new Entry<>(value, System.currentTimeMillis() + Math.max(ttlSeconds, 1) * 1000));
    }

    public void evict(String key) {
        store.remove(key);
    }

    /** 按前缀批量失效，用于「按租户失效」 */
    public void evictPrefix(String prefix) {
        store.keySet().removeIf(k -> k.startsWith(prefix));
    }

    /** 按后缀批量失效：权限缓存 key 形如 t{tenant}:u{user}，按 user 维度清理用 */
    public void evictPrefixBySuffix(String suffix) {
        store.keySet().removeIf(k -> k.endsWith(suffix));
    }

    public void clear() {
        store.clear();
    }

    public int size() {
        return store.size();
    }
}
