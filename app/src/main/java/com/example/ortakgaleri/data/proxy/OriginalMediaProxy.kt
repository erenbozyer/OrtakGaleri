package com.example.ortakgaleri.data.proxy

import com.example.ortakgaleri.data.backend.MediaStorage
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.time.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual + Caching Proxy pattern:
 * Shows lightweight thumbnail immediately and fetches/caches full-resolution bytes lazily on demand.
 */
class OriginalMediaProxyManager(
    private val storage: MediaStorage,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) {
    private val cache = ConcurrentHashMap<String, ByteArray>()

    fun isCached(mediaId: String): Boolean = cache.containsKey(mediaId)

    fun cachedIds(): Set<String> = cache.keys.toSet()

    fun previewUrl(item: MediaItem): String = item.thumbnailUrl

    suspend fun loadOriginalBytes(item: MediaItem): ByteArray {
        val existing = cache[item.id]
        if (existing != null) {
            traceRecorder?.record(
                timestamp = clock.now(),
                patternName = "Proxy",
                component = "OriginalMediaProxy",
                detail = "Önbellekten sunuldu (CACHE HIT): ${item.name}"
            )
            return existing
        }

        val fetched = storage.getOriginal(item.originalUrl)
        cache[item.id] = fetched
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Proxy",
            component = "OriginalMediaProxy",
            detail = "Orijinal indirildi ve önbelleğe alındı (${fetched.size} B): ${item.name}"
        )
        return fetched
    }

    fun clearCache() {
        cache.clear()
    }
}
