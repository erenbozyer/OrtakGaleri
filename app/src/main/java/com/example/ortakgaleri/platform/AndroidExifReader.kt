package com.example.ortakgaleri.platform

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.example.ortakgaleri.domain.model.LocalPhoto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidExifReader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun readPhoto(uri: Uri): LocalPhoto {
        val resolver = context.contentResolver
        var displayName = "IMG_${System.currentTimeMillis()}.jpg"
        var sizeBytes = 256_000L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(1024L)
            }
        }

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(1024)
        val exifTags = linkedMapOf<String, String>()
        var widthPx = 1920
        var heightPx = 1080

        resolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            exif.getAttribute(ExifInterface.TAG_MODEL)?.let { exifTags["Kamera"] = it }
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { exifTags["Çekim"] = it }
            exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { exifTags["ISO"] = it }
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            if (w > 0 && h > 0) {
                widthPx = w
                heightPx = h
            }
        }

        return LocalPhoto(
            id = "loc-" + UUID.randomUUID().toString().take(8),
            fileName = displayName,
            sizeBytes = if (bytes.isNotEmpty()) bytes.size.toLong() else sizeBytes,
            widthPx = widthPx,
            heightPx = heightPx,
            bytes = bytes,
            exifTags = exifTags,
            colorSeed = displayName.hashCode()
        )
    }

    fun createSamplePhoto(
        index: Int,
        lowResolution: Boolean = false,
        duplicateExisting: Boolean = false
    ): LocalPhoto {
        val fileName = if (duplicateExisting) {
            "IMG_kapadokya_sunrise.jpg"
        } else if (lowResolution) {
            "IMG_bulanik_kucuk_$index.jpg"
        } else {
            "IMG_galeri_demo_$index.jpg"
        }
        val sizeBytes = if (duplicateExisting) 4_250_000L else (1_800_000L + index * 123_456L)
        val width = if (lowResolution) 320 else 4032
        val height = if (lowResolution) 240 else 3024

        return LocalPhoto(
            id = "loc-" + UUID.randomUUID().toString().take(8),
            fileName = fileName,
            sizeBytes = sizeBytes,
            widthPx = width,
            heightPx = height,
            bytes = ByteArray(2048) { (index + it).toByte() },
            exifTags = mapOf(
                "Kamera" to "Pixel Demo",
                "ISO" to "${100 + (index % 4) * 100}",
                "Diyafram" to "f/1.8"
            ),
            colorSeed = index + 5
        )
    }
}
