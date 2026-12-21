package com.example.ortakgaleri.platform

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Environment
import android.provider.MediaStore
import com.example.ortakgaleri.domain.model.MediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreSaver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Saves the downloaded image into Pictures/OrtakGaleri/<folderName> via MediaStore (Android 10+).
     * If bytes come from a seeded demo item without a JPEG header, renders a clean fallback JPEG.
     */
    fun saveToGallery(folderName: String, media: MediaItem, rawBytes: ByteArray): Boolean {
        val imageBytes = if (isLikelyImage(rawBytes)) rawBytes else createFallbackJpeg(media)
        val safeFolder = folderName.replace(Regex("[^a-zA-Z0-9_\\- ]"), "").ifBlank { "OrtakGaleri" }

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, media.name.ifBlank { "${media.id}.jpg" })
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/OrtakGaleri/$safeFolder"
            )
            put(MediaStore.Images.Media.DATE_TAKEN, media.capturedAt.toEpochMilli())
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(imageBytes)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (_: Throwable) {
            resolver.delete(uri, null, null)
            false
        }
    }

    private fun isLikelyImage(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()
        return isJpeg || isPng
    }

    private fun createFallbackJpeg(media: MediaItem): ByteArray {
        val bmp = Bitmap.createBitmap(1080, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val palette = listOf(0xFF1B4965.toInt(), 0xFF2A9D8F.toInt(), 0xFF457B9D.toInt(), 0xFF6D597A.toInt())
        canvas.drawColor(palette[(media.colorSeed.and(0x7fffffff)) % palette.size])
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 48f
        }
        canvas.drawText(media.name, 64f, 360f, paint)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
