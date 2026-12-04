package com.appdiev.ApiRest.utils;

import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * Caché en memoria con vencimiento y desalojo LRU, acotada por número de entradas y por "peso" (bytes).
 * Solo guarda datos de forma temporal para no repetir solicitudes idénticas al proveedor; no persiste nada.
 */
public class TtlLruCache<K, V> {

    private record Entry<V>(V value, long expiresAt, long weight) {
    }

    private final LinkedHashMap<K, Entry<V>> map = new LinkedHashMap<>(64, 0.75f, true);
    private final int maxEntries;
    private final long maxWeight;
    private final ToLongFunction<V> weigher;
    private final Clock clock;
    private long totalWeight;
    private long hits;
    private long misses;

    public TtlLruCache(int maxEntries) {
        this(maxEntries, Long.MAX_VALUE, v -> 1, Clock.systemUTC());
    }

    public TtlLruCache(int maxEntries, long maxWeight, ToLongFunction<V> weigher, Clock clock) {
        this.maxEntries = maxEntries;
        this.maxWeight = maxWeight;
        this.weigher = weigher;
        this.clock = clock;
    }

    public synchronized V get(K key) {
        Entry<V> entry = map.get(key);
        if (entry == null) {
            misses++;
            return null;
        }
        if (entry.expiresAt() <= clock.millis()) {
            remove(key, entry);
            misses++;
            return null;
        }
        hits++;
        return entry.value();
    }

    public synchronized void put(K key, V value, Duration ttl) {
        if (value == null || ttl.isZero() || ttl.isNegative()) return;
        long weight = Math.max(0, weigher.applyAsLong(value));
        if (weight > maxWeight) return;
        Entry<V> previous = map.remove(key);
        if (previous != null) totalWeight -= previous.weight();
        map.put(key, new Entry<>(value, clock.millis() + ttl.toMillis(), weight));
        totalWeight += weight;
        evict();
    }

    public synchronized int size() {
        return map.size();
    }

    public synchronized long weight() {
        return totalWeight;
    }

    public synchronized long hits() {
        return hits;
    }

    public synchronized long misses() {
        return misses;
    }

    private void remove(K key, Entry<V> entry) {
        map.remove(key);
        totalWeight -= entry.weight();
    }

    private void evict() {
        long now = clock.millis();
        Iterator<Map.Entry<K, Entry<V>>> it = map.entrySet().iterator();
        // primero lo vencido, luego lo menos usado, hasta respetar ambos topes
        while (it.hasNext()) {
            Map.Entry<K, Entry<V>> e = it.next();
            if (e.getValue().expiresAt() <= now) {
                totalWeight -= e.getValue().weight();
                it.remove();
            }
        }
        it = map.entrySet().iterator();
        while ((map.size() > maxEntries || totalWeight > maxWeight) && it.hasNext()) {
            Map.Entry<K, Entry<V>> e = it.next();
            totalWeight -= e.getValue().weight();
            it.remove();
        }
    }
}
