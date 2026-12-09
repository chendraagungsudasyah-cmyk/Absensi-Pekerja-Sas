package com.example.data.util

import android.graphics.*
import android.util.Base64
import com.example.data.model.CapturedSelfie
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.min

object SelfieProcessor {
    private const val MAX_WIDTH = 640
    private const val JPEG_QUALITY = 70

    private val MONTHS_ID = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    fun processBitmap(
        source: Bitmap,
        employeeId: String,
        coordinateLabel: String,
        filePrefix: String = "Absensi",
        isFrontCamera: Boolean = true
    ): CapturedSelfie {
        val now = Date()
        val calendar = Calendar.getInstance().apply { time = now }
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val monthIdx = calendar.get(Calendar.MONTH)
        val year = calendar.get(Calendar.YEAR)
        val monthStr = if (monthIdx in MONTHS_ID.indices) MONTHS_ID[monthIdx] else ""
        val dateDisplay = String.format("%02d %s %d", day, monthStr, year)

        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val timeDisplay = timeFormat.format(now)

        val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val fileTimestamp = fileStampFormat.format(now)

        val cleanId = employeeId.trim().replace(Regex("[^A-Za-z0-9_-]"), "").ifEmpty { "PEGAWAI" }
        val cleanPrefix = filePrefix.trim().replace(Regex("[^A-Za-z0-9_-]"), "").ifEmpty { "Absensi" }
        val fileName = "${cleanPrefix}_${cleanId}_$fileTimestamp.jpg"

        // Scale & mirror
        val srcW = source.width
        val srcH = source.height
        val targetW = if (srcW > MAX_WIDTH) MAX_WIDTH else srcW
        val scale = targetW.toFloat() / srcW.toFloat()
        val targetH = max((srcH * scale).toInt(), 1)

        val matrix = Matrix()
        matrix.postScale(scale, scale)
        if (isFrontCamera) {
            matrix.postScale(-1f, 1f, targetW / 2f, targetH / 2f)
        }

        val scaledBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaledBitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcPaintMatrix = Matrix()
        if (isFrontCamera) {
            srcPaintMatrix.preScale(-1f, 1f)
            srcPaintMatrix.postTranslate(targetW.toFloat(), 0f)
            srcPaintMatrix.preScale(scale, scale)
            canvas.drawBitmap(source, srcPaintMatrix, paint)
        } else {
            srcPaintMatrix.preScale(scale, scale)
            canvas.drawBitmap(source, srcPaintMatrix, paint)
        }

        // Draw Watermark
        drawWatermark(canvas, targetW, targetH, dateDisplay, timeDisplay, cleanId, coordinateLabel)

        // Compress
        val baos = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
        val bytes = baos.toByteArray()
        val base64Body = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val dataUri = "data:image/jpeg;base64,$base64Body"
        val sizeKb = max(bytes.size / 1024, 1)

        return CapturedSelfie(
            bitmap = scaledBitmap,
            base64DataUri = dataUri,
            fileName = fileName,
            sizeKb = sizeKb,
            timestampLabel = "$dateDisplay • $timeDisplay",
            coordinateLabel = coordinateLabel.ifEmpty { "GPS Belum Tersedia" }
        )
    }

    private fun drawWatermark(
        canvas: Canvas,
        width: Int,
        height: Int,
        dateText: String,
        timeText: String,
        employeeId: String,
        coordText: String
    ) {
        val margin = max((width * 0.025f).toInt(), 10)
        val paddingH = max((width * 0.025f).toInt(), 10)
        val paddingV = max((width * 0.018f).toInt(), 7)
        val textSize = min(max((width * 0.026f).toInt(), 11), 18).toFloat()

        val line1 = "$dateText  •  $timeText"
        val cleanCoord = coordText.ifEmpty { "GPS Belum Tersedia" }
        val line2 = "ID: $employeeId  •  $cleanCoord"

        val textPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#27C3EB") // Cyan
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val textPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val w1 = textPaint1.measureText(line1)
        val w2 = textPaint2.measureText(line2)
        val maxTextWidth = max(w1, w2)

        val boxWidth = min(maxTextWidth + paddingH * 2, (width - margin * 2).toFloat())
        val lineSpacing = textSize * 0.4f
        val boxHeight = paddingV * 2 + textSize * 2 + lineSpacing

        val left = margin.toFloat()
        val bottom = (height - margin).toFloat()
        val top = max(bottom - boxHeight, margin.toFloat())
        val right = left + boxWidth

        // Background box
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 10, 25, 47) // Navy 65% opacity
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 39, 195, 235)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        val rect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rect, 12f, 12f, bgPaint)
        canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

        // Text lines
        val line1Y = top + paddingV + textSize * 0.85f
        val line2Y = line1Y + textSize + lineSpacing

        canvas.drawText(line1, left + paddingH, line1Y, textPaint1)
        canvas.drawText(line2, left + paddingH, line2Y, textPaint2)
    }
}
