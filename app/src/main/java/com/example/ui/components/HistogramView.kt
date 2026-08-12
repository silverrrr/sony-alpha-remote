package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun HistogramView(
    modifier: Modifier = Modifier,
    isoValue: String = "400"
) {
    Box(
        modifier = modifier
            .width(130.dp)
            .height(65.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val pointsCount = 40

            val isoOffset = isoValue.toIntOrNull() ?: 400
            val peakShift = (isoOffset % 1000) / 1000f

            fun generateCurve(phase: Float, amplitudeMultiplier: Float): Path {
                val path = Path()
                path.moveTo(0f, height)
                for (i in 0..pointsCount) {
                    val x = (i.toFloat() / pointsCount) * width
                    val normX = i.toFloat() / pointsCount
                    // Gaussian bell curves + sin ripple for histogram simulation
                    val bell = Math.exp(-((normX - 0.45f - peakShift * 0.2f) * (normX - 0.45f - peakShift * 0.2f)) / 0.08).toFloat()
                    val ripple = (sin(normX * 12 + phase) * 0.15f + 0.15f)
                    val valY = (bell * 0.85f + ripple) * amplitudeMultiplier
                    val y = height - (valY * height).coerceIn(0f, height * 0.95f)
                    path.lineTo(x, y)
                }
                path.lineTo(width, height)
                path.close()
                return path
            }

            val rPath = generateCurve(0.5f, 0.7f)
            val gPath = generateCurve(1.2f, 0.85f)
            val bPath = generateCurve(2.1f, 0.6f)
            val lumPath = generateCurve(1.5f, 0.9f)

            drawPath(rPath, color = Color.Red.copy(alpha = 0.35f))
            drawPath(gPath, color = Color.Green.copy(alpha = 0.35f))
            drawPath(bPath, color = Color.Blue.copy(alpha = 0.35f))
            drawPath(lumPath, color = Color.White.copy(alpha = 0.8f), style = Stroke(width = 1.5f))
        }
    }
}
