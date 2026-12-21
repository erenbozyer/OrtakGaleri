package com.example.ortakgaleri.domain.model

import com.example.ortakgaleri.domain.strategy.StoragePolicy
import java.time.Instant

data class LocalPhoto(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
    val bytes: ByteArray,
    val exifTags: Map<String, String> = emptyMap(),
    val colorSeed: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LocalPhoto) return false
        return id == other.id &&
            fileName == other.fileName &&
            sizeBytes == other.sizeBytes &&
            widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            bytes.contentEquals(other.bytes) &&
            exifTags == other.exifTags &&
            colorSeed == other.colorSeed
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + exifTags.hashCode()
        result = 31 * result + colorSeed
        return result
    }
}

data class UploadContext(
    val targetSpaceId: String,
    val targetAlbumId: String,
    val uploaderId: String,
    val policy: StoragePolicy,
    val now: Instant,
    val exifSummary: Map<String, String> = emptyMap(),
    val thumbnailUrl: String? = null,
    val trace: MutableList<String> = mutableListOf()
)

data class UploadResult(
    val mediaItem: MediaItem,
    val pipelineTrace: List<String>
)

data class QualityIssue(
    val photoId: String,
    val fileName: String,
    val reason: String
)
