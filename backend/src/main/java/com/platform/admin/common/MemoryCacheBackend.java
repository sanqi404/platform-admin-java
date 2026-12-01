package com.platform.admin.common;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内缓存：单机开发默认后端。重启即失效，多副本之间不可见。
 */
public class MemoryCacheBackend implements CacheBackend {

    private record Entry(String value, long expireAt) {
        boolean expired(long now) {
            return expireAt > 0 && expireAt <= now;
        }
    }

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    @Override
    public String get(String key) {
        Entry e = store.get(key);
        if (e == null) {
            return null;
        }
        if (e.expired(System.currentTimeMillis())) {
            store.remove(key);
            return null;
        }
        return e.value();
    }

    @Override
    public void put(String key, String value, int ttlSeconds) {
        long expireAt = ttlSeconds > 0 ? System.currentTimeMillis() + ttlSeconds * 1000L : 0L;
        store.put(key, new Entry(value, expireAt));
    }

    @Override
    public boolean exists(String key) {
        return get(key) != null;
    }

    @Override
    public void evict(String key) {
        store.remove(key);
    }

    @Override
    public void evictPrefix(String prefix) {
        store.keySet().removeIf(k -> k.startsWith(prefix));
    }

    @Override
    public void evictSuffix(String suffix) {
        store.keySet().removeIf(k -> k.endsWith(suffix));
    }

    @Override
    public void clear() {
        store.clear();
    }

    @Override
    public long size() {
        long now = System.currentTimeMillis();
        return store.values().stream().filter(e -> !e.expired(now)).count();
    }

    @Override
    public String backend() {
        return "memory";
    }
}
