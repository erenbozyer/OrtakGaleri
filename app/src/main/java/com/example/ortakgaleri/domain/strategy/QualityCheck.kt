package com.example.ortakgaleri.domain.strategy

import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.QualityIssue

/**
 * Strategy pattern: Pluggable pre-upload media quality and duplicate filters.
 */
interface QualityCheck {
    val name: String
    fun analyze(batch: List<LocalPhoto>, existing: List<MediaItem> = emptyList()): List<QualityIssue>
}

class DuplicateNameOrSizeCheck : QualityCheck {
    override val name: String = "Kopya Dosya Kontrolü"

    override fun analyze(batch: List<LocalPhoto>, existing: List<MediaItem>): List<QualityIssue> {
        val issues = mutableListOf<QualityIssue>()
        val seenKeys = existing.map { "${it.name.lowercase()}:${it.sizeBytes}" }.toMutableSet()

        for (photo in batch) {
            val key = "${photo.fileName.lowercase()}:${photo.sizeBytes}"
            if (!seenKeys.add(key)) {
                issues += QualityIssue(
                    photoId = photo.id,
                    fileName = photo.fileName,
                    reason = "Kopya fotoğraf tespit edildi (aynı ad ve boyut)"
                )
            }
        }
        return issues
    }
}

class MinResolutionCheck(
    private val minWidthPx: Int = 800,
    private val minHeightPx: Int = 600
) : QualityCheck {
    override val name: String = "Düşük Çözünürlük / Bulanık Kontrolü"

    override fun analyze(batch: List<LocalPhoto>, existing: List<MediaItem>): List<QualityIssue> =
        batch.filter { it.widthPx < minWidthPx || it.heightPx < minHeightPx }
            .map {
                QualityIssue(
                    photoId = it.id,
                    fileName = it.fileName,
                    reason = "Düşük çözünürlük (${it.widthPx}x${it.heightPx} < ${minWidthPx}x${minHeightPx})"
                )
            }
}

class CompositeQualityCheck(
    private val checks: List<QualityCheck>
) : QualityCheck {
    override val name: String = "Birleşik Kalite Kontrolü"

    override fun analyze(batch: List<LocalPhoto>, existing: List<MediaItem>): List<QualityIssue> =
        checks.flatMap { it.analyze(batch, existing) }
}
