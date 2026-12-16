package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun AbstractAppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF6F9FD),
                        Color(0xFFEEF4FB),
                        Color(0xFFE9F1FA)
                    )
                )
            )
    ) {
        // Vector architectural parking deck base layer
        Image(
            painter = painterResource(id = R.drawable.img_abstract_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.70f
        )

        // Crisp, responsive architectural multi-story parking building pattern
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawParkingBuildingAbstractPattern()
        }

        // Gentle contrast veil so white cards & dark typography stay ultra-legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color(0xFFF8FAFC).copy(alpha = 0.22f),
                            Color(0xFFF1F5F9).copy(alpha = 0.30f)
                        )
                    )
                )
        )

        content()
    }
}

private fun DrawScope.drawParkingBuildingAbstractPattern() {
    val w = size.width
    val h = size.height
    val primaryBlue = Color(0xFF015AAA)
    val skyBlue = Color(0xFF0284C7)
    val slateInk = Color(0xFF1E293B)

    val lineStroke = 1.4.dp.toPx()
    val thickStroke = 2.2.dp.toPx()
    val dashEffect = PathEffect.dashPathEffect(
        floatArrayOf(10.dp.toPx(), 8.dp.toPx()),
        phase = 0f
    )

    // 1. Isometric Multi-Level Parking Building Tiers (Top-Right architectural silhouette)
    val deckLevels = 3
    for (i in 0 until deckLevels) {
        val yOffset = h * (0.04f + i * 0.085f)
        val deckPath = Path().apply {
            moveTo(w * 0.44f + i * 16.dp.toPx(), yOffset + h * 0.045f)
            lineTo(w * 1.04f, yOffset - h * 0.02f)
            lineTo(w * 1.04f, yOffset + h * 0.052f)
            lineTo(w * 0.50f + i * 16.dp.toPx(), yOffset + h * 0.115f)
            close()
        }
        drawPath(
            path = deckPath,
            color = primaryBlue.copy(alpha = 0.045f - i * 0.008f)
        )
        drawPath(
            path = deckPath,
            color = primaryBlue.copy(alpha = 0.08f),
            style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
        )

        // Subtle parking stall ticks on each elevated deck floor
        val bayCount = 4
        for (b in 0 until bayCount) {
            val t = (b + 1).toFloat() / (bayCount + 1).toFloat()
            val startX = lerp(w * 0.48f + i * 16.dp.toPx(), w * 0.96f, t)
            val startY = lerp(yOffset + h * 0.045f, yOffset - h * 0.01f, t)
            drawLine(
                color = skyBlue.copy(alpha = 0.11f),
                start = Offset(startX, startY),
                end = Offset(startX + 14.dp.toPx(), startY + 26.dp.toPx()),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round
            )
        }
    }

    // Structural columns supporting the parking building decks (Top-Right)
    val pillarXs = listOf(w * 0.56f, w * 0.78f, w * 0.93f)
    pillarXs.forEachIndexed { idx, px ->
        val pyTop = h * (0.055f - idx * 0.015f)
        val pyBottom = pyTop + h * 0.24f
        drawLine(
            color = slateInk.copy(alpha = 0.055f),
            start = Offset(px, pyTop),
            end = Offset(px, pyBottom),
            strokeWidth = 6.dp.toPx(),
            cap = StrokeCap.Butt
        )
        // Subtle safety stripe accent near column base
        drawLine(
            color = Color(0xFFF59E0B).copy(alpha = 0.14f),
            start = Offset(px, pyBottom - 14.dp.toPx()),
            end = Offset(px, pyBottom),
            strokeWidth = 6.dp.toPx()
        )
    }

    // 2. Curved Parking Ramp & Dashed Drive-Aisle Lane (Sweeping across middle)
    val rampLanePath = Path().apply {
        moveTo(-w * 0.05f, h * 0.34f)
        cubicTo(
            w * 0.28f, h * 0.29f,
            w * 0.55f, h * 0.43f,
            w * 1.05f, h * 0.37f
        )
    }
    drawPath(
        path = rampLanePath,
        color = primaryBlue.copy(alpha = 0.05f),
        style = Stroke(width = 34.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = rampLanePath,
        color = skyBlue.copy(alpha = 0.16f),
        style = Stroke(width = lineStroke, pathEffect = dashEffect, cap = StrokeCap.Round)
    )

    // 3. Angled Parking Bay Matrix (Mid-Left & Mid-Right subtle blueprint lines)
    val leftBaysOriginY = h * 0.44f
    for (row in 0..3) {
        val y = leftBaysOriginY + row * 28.dp.toPx()
        drawLine(
            color = primaryBlue.copy(alpha = 0.085f),
            start = Offset(0f, y),
            end = Offset(w * 0.19f, y - 18.dp.toPx()),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round
        )
    }
    // Parking bay curb line (Mid-Left)
    drawLine(
        color = skyBlue.copy(alpha = 0.09f),
        start = Offset(w * 0.19f, leftBaysOriginY - 26.dp.toPx()),
        end = Offset(w * 0.19f, leftBaysOriginY + 96.dp.toPx()),
        strokeWidth = thickStroke,
        cap = StrokeCap.Round
    )

    // Mid-Right angled parking bays + directional chevrons
    val rightBaysOriginY = h * 0.52f
    for (row in 0..3) {
        val y = rightBaysOriginY + row * 28.dp.toPx()
        drawLine(
            color = skyBlue.copy(alpha = 0.09f),
            start = Offset(w * 0.81f, y + 18.dp.toPx()),
            end = Offset(w * 1.02f, y),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round
        )
    }
    drawLine(
        color = primaryBlue.copy(alpha = 0.085f),
        start = Offset(w * 0.81f, rightBaysOriginY + 8.dp.toPx()),
        end = Offset(w * 0.81f, rightBaysOriginY + 114.dp.toPx()),
        strokeWidth = thickStroke,
        cap = StrokeCap.Round
    )

    // Directional lane chevrons ("up/forward ramp" arrows) in lower-mid aisle
    val chevronCenterX = w * 0.16f
    val chevronStartY = h * 0.68f
    for (c in 0..2) {
        val cy = chevronStartY + c * 15.dp.toPx()
        val chevron = Path().apply {
            moveTo(chevronCenterX - 10.dp.toPx(), cy + 7.dp.toPx())
            lineTo(chevronCenterX, cy)
            lineTo(chevronCenterX + 10.dp.toPx(), cy + 7.dp.toPx())
        }
        drawPath(
            path = chevron,
            color = primaryBlue.copy(alpha = 0.11f - c * 0.02f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // 4. Lower-Left Stacked Parking Building Levels & Ramp Silhouette
    val bottomDeckPath1 = Path().apply {
        moveTo(-w * 0.04f, h * 0.77f)
        lineTo(w * 0.52f, h * 0.84f)
        lineTo(w * 0.46f, h * 0.92f)
        lineTo(-w * 0.04f, h * 0.85f)
        close()
    }
    drawPath(
        path = bottomDeckPath1,
        color = primaryBlue.copy(alpha = 0.045f)
    )
    drawPath(
        path = bottomDeckPath1,
        color = primaryBlue.copy(alpha = 0.075f),
        style = Stroke(width = 1.dp.toPx())
    )

    val bottomDeckPath2 = Path().apply {
        moveTo(-w * 0.04f, h * 0.86f)
        lineTo(w * 0.62f, h * 0.94f)
        lineTo(w * 0.56f, h * 1.02f)
        lineTo(-w * 0.04f, h * 0.94f)
        close()
    }
    drawPath(
        path = bottomDeckPath2,
        color = skyBlue.copy(alpha = 0.055f)
    )

    // 5. Minimalist Geometric Parking Sign Emblem "[ P ]" Watermark (Bottom-Right & Top-Left subtle)
    drawParkingSignWatermark(
        topLeft = Offset(w * 0.76f, h * 0.76f),
        boxSize = 62.dp.toPx(),
        color = primaryBlue.copy(alpha = 0.085f),
        strokeWidth = 2.dp.toPx()
    )
    drawParkingSignWatermark(
        topLeft = Offset(w * 0.07f, h * 0.10f),
        boxSize = 42.dp.toPx(),
        color = skyBlue.copy(alpha = 0.075f),
        strokeWidth = 1.6.dp.toPx()
    )
}

private fun DrawScope.drawParkingSignWatermark(
    topLeft: Offset,
    boxSize: Float,
    color: Color,
    strokeWidth: Float
) {
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(boxSize * 0.22f, boxSize * 0.22f),
        style = Stroke(width = strokeWidth)
    )

    // Geometric letter "P" inside the frame
    val stemX = topLeft.x + boxSize * 0.34f
    val topY = topLeft.y + boxSize * 0.24f
    val midY = topLeft.y + boxSize * 0.54f
    val bottomY = topLeft.y + boxSize * 0.76f
    val loopRightX = topLeft.x + boxSize * 0.68f

    val pPath = Path().apply {
        moveTo(stemX, bottomY)
        lineTo(stemX, topY)
        lineTo(topLeft.x + boxSize * 0.52f, topY)
        cubicTo(
            loopRightX, topY,
            loopRightX, midY,
            topLeft.x + boxSize * 0.52f, midY
        )
        lineTo(stemX, midY)
    }
    drawPath(
        path = pPath,
        color = color,
        style = Stroke(
            width = strokeWidth * 1.45f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float {
    return start + (stop - start) * fraction
}
