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
import com.example.data.models.HistogramData
import kotlin.math.sin

/**
 * Real-time histogram. When [histogram] (real per-frame data from the live view) is
 * provided it draws the actual RGB/luminance distribution; otherwise it falls back to a
 * simulated bell-curve so the widget still shows something in simulation mode.
 */
@Composable
fun HistogramView(
    modifier: Modifier = Modifier,
    isoValue: String = "400",
    histogram: HistogramData? = null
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

            if (histogram != null && histogram.sampleCount > 0) {
                // ---- Real data: draw R/G/B filled curves + white luminance line ----
                val max = histogram.maxCount.coerceAtLeast(1)

                fun curve(counts: IntArray): Path {
                    val path = Path()
                    path.moveTo(0f, height)
                    val n = counts.size - 1
                    for (i in 0..n) {
                        val x = (i.toFloat() / n) * width
                        val norm = counts[i].toFloat() / max
                        val y = height - (norm * height).coerceIn(0f, height)
                        path.lineTo(x, y)
                    }
                    path.lineTo(width, height)
                    path.close()
                    return path
                }

                drawPath(curve(histogram.redCounts), color = Color.Red.copy(alpha = 0.35f))
                drawPath(curve(histogram.greenCounts), color = Color.Green.copy(alpha = 0.35f))
                drawPath(curve(histogram.blueCounts), color = Color.Blue.copy(alpha = 0.35f))

                // White luminance outline
                val lumPath = Path()
                val n = histogram.lumCounts.size - 1
                for (i in 0..n) {
                    val x = (i.toFloat() / n) * width
                    val norm = histogram.lumCounts[i].toFloat() / max
                    val y = height - (norm * height).coerceIn(0f, height)
                    if (i == 0) lumPath.moveTo(x, y) else lumPath.lineTo(x, y)
                }
                drawPath(lumPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 1.5f))
            } else {
                // ---- Simulation fallback (Gaussian + sin ripple) ----
                val pointsCount = 40
                val isoOffset = isoValue.toIntOrNull() ?: 400
                val peakShift = (isoOffset % 1000) / 1000f

                fun generateCurve(phase: Float, amplitudeMultiplier: Float): Path {
                    val path = Path()
                    path.moveTo(0f, height)
                    for (i in 0..pointsCount) {
                        val x = (i.toFloat() / pointsCount) * width
                        val normX = i.toFloat() / pointsCount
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

                drawPath(generateCurve(0.5f, 0.7f), color = Color.Red.copy(alpha = 0.35f))
                drawPath(generateCurve(1.2f, 0.85f), color = Color.Green.copy(alpha = 0.35f))
                drawPath(generateCurve(2.1f, 0.6f), color = Color.Blue.copy(alpha = 0.35f))
                drawPath(generateCurve(1.5f, 0.9f), color = Color.White.copy(alpha = 0.8f), style = Stroke(width = 1.5f))
            }
        }
    }
}
