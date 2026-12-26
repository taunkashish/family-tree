package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Stores lightweight 256px JPEG thumbnails in app-private storage and supports
 * Base64 serialization/deserialization for portable JSON and Google Drive sync.
 */
class ThumbnailStorage(private val context: Context) {

    private val avatarDir: File by lazy {
        File(context.filesDir, "avatars").apply {
            if (!exists()) mkdirs()
        }
    }

    fun savePickedPhotoThumbnail(memberId: String, sourceUri: Uri): String? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 512) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            val scaled = scaleDownKeepingAspect(decoded, 256)
            val targetFile = File(avatarDir, "$memberId.jpg")
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            targetFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun encodeThumbnailToBase64(photoPath: String?): String? {
        if (photoPath.isNullOrBlank()) return null
        val file = File(photoPath)
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            if (bytes.isEmpty()) return null
            // Ensure compact size if someone placed a larger file
            if (bytes.size > 80_000) {
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val scaled = scaleDownKeepingAspect(bmp, 220)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
                if (scaled !== bmp) bmp.recycle()
                scaled.recycle()
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            } else {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToThumbnail(memberId: String, base64: String?): String? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val targetFile = File(avatarDir, "$memberId.jpg")
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
            }
            targetFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun deleteThumbnail(photoPath: String?) {
        if (photoPath.isNullOrBlank()) return
        try {
            File(photoPath).delete()
        } catch (_: Exception) {
        }
    }

    private fun scaleDownKeepingAspect(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxEdge && height <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / max(width, height).toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
