package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.models.HistogramData

/**
 * Computes a real luminance + RGB histogram from a live-view frame.
 *
 * To keep per-frame CPU low we sample a subset of pixels (stride) rather than every
 * pixel — the live-view JPEG is already downsampled to ~960px, and a representative
 * sample gives an accurate-enough distribution for a small on-screen histogram.
 */
object HistogramComputer {

    /** Compute histogram from a bitmap. [maxSamples] caps how many pixels we read. */
    fun compute(bmp: Bitmap, maxSamples: Int = 20_000): HistogramData? {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return null
        val lum = IntArray(HistogramData.LEVELS)
        val r = IntArray(HistogramData.LEVELS)
        val g = IntArray(HistogramData.LEVELS)
        val b = IntArray(HistogramData.LEVELS)

        val total = bmp.width.toLong() * bmp.height.toLong()
        val stride = ((total / maxSamples).toInt()).coerceAtLeast(1)

        var sampled = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val px = bmp.getPixel(x, y)
                val red = (px shr 16) and 0xFF
                val green = (px shr 8) and 0xFF
                val blue = px and 0xFF
                // Luminance: Rec.709 coefficients
                val l = ((0.2126f * red + 0.7152f * green + 0.0722f * blue)).toInt().coerceIn(0, 255)
                lum[l]++
                r[red]++
                g[green]++
                b[blue]++
                sampled++
                x += stride
            }
            y += stride
        }

        if (sampled == 0) return null
        return HistogramData(lum, r, g, b, sampled)
    }
}
