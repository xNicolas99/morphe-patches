package org.ungoogled.honorweather;

import java.util.LinkedHashMap;

/** Keep a bounded set of recent Open-Meteo responses. Keys contain search terms or coordinates. */
final class WeatherCache<T> {
    private static final long KEEP_MS = 2 * 60 * 1000L;
    private static final int CAPACITY = 32;

    private static final class Entry<T> {
        final long at;
        final T value;

        Entry(long at, T value) {
            this.at = at;
            this.value = value;
        }
    }

    private final LinkedHashMap<String, Entry<T>> responses = new LinkedHashMap<>();
    private final Object[] locks = new Object[64];

    WeatherCache() {
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
    }

    /** Serialize identical downloads without keeping one lock and URL per request forever. */
    Object lock(String url) {
        return locks[Math.floorMod(url.hashCode(), locks.length)];
    }

    synchronized T get(String url, long now) {
        responses.values().removeIf(entry -> now - entry.at >= KEEP_MS);
        Entry<T> entry = responses.get(url);
        return entry == null ? null : entry.value;
    }

    synchronized void put(String url, T value, long now) {
        responses.put(url, new Entry<>(now, value));
        if (responses.size() > CAPACITY) responses.remove(responses.keySet().iterator().next());
    }
}
