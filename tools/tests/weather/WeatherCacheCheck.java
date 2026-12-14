package org.ungoogled.honorweather;

import java.util.HashSet;
import java.util.Set;

public final class WeatherCacheCheck {
    public static void main(String[] args) {
        WeatherCache<String> cache = new WeatherCache<>();
        cache.put("a", "forecast", 0);
        cache.put("b", "air", 100);
        if (!"forecast".equals(cache.get("a", 119999))) throw new AssertionError("expired too early");
        if (cache.get("a", 120000) != null) throw new AssertionError("stale forecast returned");
        if (!"air".equals(cache.get("b", 120000))) throw new AssertionError("unrelated response removed");

        Set<Object> locks = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String key = "search-" + i;
            cache.put(key, "result", 120001);
            Object lock = cache.lock(key);
            if (lock != cache.lock(new String(key))) throw new AssertionError("lock not shared");
            locks.add(lock);
        }
        if (locks.size() > 64) throw new AssertionError("unbounded locks");
        if (cache.get("search-967", 120001) != null || cache.get("search-968", 120001) == null) {
            throw new AssertionError("oldest results not evicted at capacity");
        }
        System.out.println("Weather cache expiry, capacity and lock reuse passed");
    }
}
