# Code review: `SimpleCache`

Each call is thread-safe, but the cache is not ready for production: memory grows without limit until the JVM runs out of heap, and a hot key expiring sends a burst of identical queries to the database. I would replace it with Caffeine (see the end); the issues below are what a hand-written version would have to fix.

Worked figures assume 300 writes/s and a hot key read 2,000 times/s, which fits the brief's "thousands of reads, hundreds of writes".

## Must fix before production

| # | Issue | Impact | Fix |
|---|-------|--------|-----|
| 1 | Expired entries are never removed | `get` only checks expiry and leaves the entry in the map. At 300 writes/s of distinct keys the map holds 1.08 M entries after an hour, of which 18 k are valid. Longer GC pauses → `OutOfMemoryError` → restart with an empty cache → stampede (3). | Remove expired entries proactively. The TTL is the same for every entry, so write order is expiry order: drain a FIFO queue of writes from its head. Use `remove(key, entry)` so a newer value for the same key is not deleted. A full scan on every `put` costs ~5.4 M checks/s. |
| 2 | No size limit | Even with expiry, the cache holds write rate × TTL entries. A burst of 50 k distinct keys/s × 60 s × 5 KB ≈ 15 GB, well beyond a typical heap. | Cap by entry count, or by weight if value sizes vary, and evict (e.g. LRU) when full. Don't throttle writes. |
| 3 | No atomic get-or-load (cache stampede) | Callers must write get → load → put. When a hot key expires, every reader misses until the first load finishes: 2,000/s × 200 ms ≈ 400 identical DB queries. The connection pool (HikariCP default: 10) runs out and the whole service stalls. | Add `getOrLoad(key, loader)` (below), so each key is loaded once. |
| 4 | Age measured with the wall clock | `currentTimeMillis()` can jump (NTP correction, manual change, VM resume). Backwards: stale data is served. Forwards: everything expires at once → stampede. | Use `System.nanoTime()`, which only moves forward, and inject it (8). |

```kotlin
// ticker as in 8; isExpired(e) = ticker() - e.timestamp >= ttl.toNanos()
fun getOrLoad(key: K, loader: (K) -> V): V =
    cache.compute(key) { _, existing ->
        if (existing != null && !isExpired(existing)) existing
        else CacheEntry(loader(key), ticker())
    }!!.value
```

`compute`, not `computeIfAbsent`: an expired entry is still in the map, so `computeIfAbsent` would keep returning it.
The loader runs while part of the map is locked, so it must be fast and must not call this cache.

## Should fix

| # | Issue | Impact | Fix |
|---|-------|--------|-----|
| 5 | `size()` counts expired entries | Reports 1.08 M when 18 k are usable, so dashboards and alerts are wrong. | Mostly solved by 1. Until then, document it. |
| 6 | Nullable keys and values | A null key compiles but `ConcurrentHashMap` throws `NullPointerException`. A null from `get` can mean missing, expired or a stored null, so "not found" can't be cached and unknown IDs hit the DB every time. | Declare `SimpleCache<K : Any, V : Any>`. Cache "not found" as an explicit marker with a shorter TTL. |
| 7 | No `invalidate` / `clear` | After the source changes, readers get the old value for up to 60 s. Each instance has its own copy. | Add `invalidate(key)` and `clear()`. Evict on update rather than writing the new value, because a concurrent reader can put the old one back. Across instances: a shorter TTL, broadcast invalidation or a shared cache. |
| 8 | TTL and clock are hard-coded | The TTL can't be configured per use case. Testing expiry needs real sleeps, which makes tests slow and flaky. | Constructor parameters `ttl: Duration` and `ticker: () -> Long = System::nanoTime`. Tests pass a fake ticker. |

## Minor

| # | Issue | Impact | Fix |
|---|-------|--------|-----|
| 9 | No metrics | No way to tell whether the cache helps or whether 60 s is the right TTL. | Counters for hits, misses, evictions and load time (e.g. Micrometer). Don't log every call. |
| 10 | Mutable values are shared | `CacheEntry` is only shallowly immutable: every caller gets the same object, so one caller's change is seen by all, and concurrent iteration can throw `ConcurrentModificationException`. | Cache immutable values, or copy them in and out. |

Individual `get` and `put` calls are already thread-safe, and `CacheEntry` is replaced as a whole, so a reader never sees a value paired with the wrong timestamp.

## Recommendation: use Caffeine

Rather than maintain a hand-written cache, use Caffeine (it also backs Spring's `@Cacheable`). It covers 1–5, 8 and 9:

```kotlin
val cache: Cache<K, V> = Caffeine.newBuilder()
    .expireAfterWrite(Duration.ofMinutes(1))   // removes expired entries (1), monotonic clock (4)
    .maximumSize(100_000)                      // size limit with eviction (2)
    .recordStats()                             // metrics (9)
    .ticker(Ticker.systemTicker())             // replace with a fake in tests (8)
    .build()

val value = cache.get(key) { loadFromDb(it) }  // each key loaded once (3)
```

Issues 6, 7 and 10 still need code: non-null type parameters, `invalidate` calls when data changes, and immutable values.
