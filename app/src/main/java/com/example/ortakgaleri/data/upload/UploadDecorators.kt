package com.example.ortakgaleri.data.upload

import com.example.ortakgaleri.data.backend.MediaStorage
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.UploadContext
import com.example.ortakgaleri.domain.model.UploadResult
import com.example.ortakgaleri.domain.repository.MediaUploader
import com.example.ortakgaleri.domain.time.Clock
import java.util.UUID

/**
 * Decorator pattern — ConcreteComponent: uploads raw original bytes to storage.
 */
class RawUploader(
    private val storage: MediaStorage,
    private val traceRecorder: PatternTraceRecorder? = null
) : MediaUploader {
    override suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult {
        ctx.trace += "RawUploader: '${photo.fileName}' (${photo.sizeBytes} B) -> ${ctx.policy.bucket}"
        val key = "${photo.id}-${photo.fileName}"
        val originalUrl = storage.putOriginal(ctx.policy.bucket, key, photo.bytes)
        val expiresAt = ctx.policy.expiresAt(ctx.now)

        traceRecorder?.record(
            timestamp = ctx.now,
            patternName = "Decorator",
            component = "RawUploader",
            detail = "Orijinal yüklendi (${ctx.policy.bucket}), TTL=${expiresAt?.toString() ?: "Kalıcı"}"
        )

        val item = MediaItem(
            id = "med-" + UUID.randomUUID().toString().take(8),
            name = photo.fileName,
            sizeBytes = photo.sizeBytes,
            thumbnailUrl = ctx.thumbnailUrl ?: originalUrl,
            originalUrl = originalUrl,
            uploaderId = ctx.uploaderId,
            capturedAt = ctx.now,
            uploadedAt = ctx.now,
            expiresAt = expiresAt,
            exifSummary = ctx.exifSummary.toMap(),
            widthPx = photo.widthPx,
            heightPx = photo.heightPx,
            colorSeed = photo.colorSeed
        )
        return UploadResult(mediaItem = item, pipelineTrace = ctx.trace.toList())
    }
}

/**
 * Decorator 1: Extracts/enriches EXIF metadata before delegating.
 */
class ExifExtractingUploader(
    private val inner: MediaUploader,
    private val traceRecorder: PatternTraceRecorder? = null
) : MediaUploader {
    override suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult {
        val mergedExif = linkedMapOf<String, String>().apply {
            put("Çözünürlük", "${photo.widthPx}x${photo.heightPx}")
            put("Boyut", "${(photo.sizeBytes / 1024).coerceAtLeast(1)} KB")
            putAll(photo.exifTags)
            if (!containsKey("Kamera")) put("Kamera", "Android Demo Cam")
        }
        ctx.trace += "ExifExtractingUploader: ${mergedExif.size} EXIF etiketi korundu"
        traceRecorder?.record(
            timestamp = ctx.now,
            patternName = "Decorator",
            component = "ExifExtractingUploader",
            detail = "EXIF korundu: ${mergedExif.entries.joinToString { "${it.key}=${it.value}" }}"
        )
        return inner.upload(photo, ctx.copy(exifSummary = mergedExif))
    }
}

/**
 * Decorator 2: Generates and uploads a valid scaled JPEG preview thumbnail.
 */
class ThumbnailUploader(
    private val inner: MediaUploader,
    private val storage: MediaStorage,
    private val traceRecorder: PatternTraceRecorder? = null
) : MediaUploader {
    override suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult {
        val thumbBytes = createThumbnailBytes(photo.bytes)
        val thumbUrl = storage.putThumbnail(ctx.policy.bucket, "${photo.id}-thumb.jpg", thumbBytes)
        ctx.trace += "ThumbnailUploader: JPEG önizleme üretildi (${thumbBytes.size} B)"
        traceRecorder?.record(
            timestamp = ctx.now,
            patternName = "Decorator",
            component = "ThumbnailUploader",
            detail = "Hafif önizleme üretildi -> $thumbUrl"
        )
        return inner.upload(photo, ctx.copy(thumbnailUrl = thumbUrl))
    }

    private fun createThumbnailBytes(source: ByteArray): ByteArray {
        return runCatching {
            val decoded = android.graphics.BitmapFactory.decodeByteArray(source, 0, source.size)
                ?: return source
            val maxDim = 480
            val scale = minOf(
                maxDim.toFloat() / decoded.width.coerceAtLeast(1),
                maxDim.toFloat() / decoded.height.coerceAtLeast(1),
                1f
            )
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) {
                android.graphics.Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
            val out = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            val result = out.toByteArray()
            if (result.isNotEmpty()) result else source
        }.getOrDefault(source)
    }
}

/**
 * Decorator 3: Retries transient upload failures transparently.
 */
class RetryUploader(
    private val inner: MediaUploader,
    private val maxRetries: Int = 2,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) : MediaUploader {
    override suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt <= maxRetries) {
            attempt++
            try {
                ctx.trace += "RetryUploader: deneme #$attempt"
                val result = inner.upload(photo, ctx)
                traceRecorder?.record(
                    timestamp = clock.now(),
                    patternName = "Decorator",
                    component = "RetryUploader",
                    detail = "Yükleme hattı başarılı (deneme #$attempt)"
                )
                return result
            } catch (t: Throwable) {
                lastError = t
                ctx.trace += "RetryUploader: deneme #$attempt başarısız (${t.message})"
            }
        }
        throw lastError ?: IllegalStateException("Yükleme başarısız")
    }
}
