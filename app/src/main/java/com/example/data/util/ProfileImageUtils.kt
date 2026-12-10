package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ProfileImageUtils {
    private const val MAX_DIMENSION_PX = 480
    private const val JPEG_QUALITY = 80

    suspend fun encodeUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaledBitmap(context, uri, MAX_DIMENSION_PX) ?: return@withContext null
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
            val bytes = baos.toByteArray()
            if (bytes.isEmpty()) return@withContext null
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64OrDataUri: String?): Bitmap? {
        val raw = base64OrDataUri?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return try {
            val cleanBase64 = if (raw.contains(",")) {
                raw.substringAfter(",")
            } else {
                raw
            }
            val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val srcWidth = info.size.width
                val srcHeight = info.size.height
                val largest = max(srcWidth, srcHeight)
                if (largest > maxDimension && srcWidth > 0 && srcHeight > 0) {
                    val scale = maxDimension.toFloat() / largest.toFloat()
                    val targetW = max((srcWidth * scale).roundToInt(), 1)
                    val targetH = max((srcHeight * scale).roundToInt(), 1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        } else {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val decodedMax = max(decoded.width, decoded.height)
            if (decodedMax > maxDimension) {
                val scale = maxDimension.toFloat() / decodedMax.toFloat()
                val targetW = max((decoded.width * scale).roundToInt(), 1)
                val targetH = max((decoded.height * scale).roundToInt(), 1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
        }
    }
}
