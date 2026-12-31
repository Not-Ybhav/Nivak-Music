package com.nivak.player.ui.components

import android.graphics.Bitmap

/**
 * Fast iterative integer box blur for pre-blurring downsampled backdrop previews
 * on pre-API 31 devices where RenderEffect hardware blur is unavailable.
 * Ported directly from Obsidian-Music's StackBlur implementation.
 */
object StackBlur {

    fun blur(source: Bitmap, radius: Int, iterations: Int = 3): Bitmap {
        if (radius <= 0 || source.width <= 1 || source.height <= 1) {
            return source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)
        copy.getPixels(pixels, 0, w, 0, 0, w, h)

        val buffer = IntArray(w * h)
        val windowSize = 2 * radius + 1

        repeat(iterations) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOffset = y * w
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var aSum = 0L

                for (ix in -radius..radius) {
                    val px = pixels[rowOffset + ix.coerceIn(0, w - 1)]
                    aSum += (px ushr 24) and 0xFF
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }

                for (x in 0 until w) {
                    buffer[rowOffset + x] = (
                        ((aSum / windowSize).toInt().coerceIn(0, 255) shl 24) or
                            ((rSum / windowSize).toInt().coerceIn(0, 255) shl 16) or
                            ((gSum / windowSize).toInt().coerceIn(0, 255) shl 8) or
                            (bSum / windowSize).toInt().coerceIn(0, 255)
                        )

                    val removePx = pixels[rowOffset + (x - radius).coerceIn(0, w - 1)]
                    aSum -= (removePx ushr 24) and 0xFF
                    rSum -= (removePx shr 16) and 0xFF
                    gSum -= (removePx shr 8) and 0xFF
                    bSum -= removePx and 0xFF

                    val addPx = pixels[rowOffset + (x + radius + 1).coerceIn(0, w - 1)]
                    aSum += (addPx ushr 24) and 0xFF
                    rSum += (addPx shr 16) and 0xFF
                    gSum += (addPx shr 8) and 0xFF
                    bSum += addPx and 0xFF
                }
            }

            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var aSum = 0L

                for (iy in -radius..radius) {
                    val px = buffer[iy.coerceIn(0, h - 1) * w + x]
                    aSum += (px ushr 24) and 0xFF
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }

                for (y in 0 until h) {
                    pixels[y * w + x] = (
                        ((aSum / windowSize).toInt().coerceIn(0, 255) shl 24) or
                            ((rSum / windowSize).toInt().coerceIn(0, 255) shl 16) or
                            ((gSum / windowSize).toInt().coerceIn(0, 255) shl 8) or
                            (bSum / windowSize).toInt().coerceIn(0, 255)
                        )

                    val removePx = buffer[(y - radius).coerceIn(0, h - 1) * w + x]
                    aSum -= (removePx ushr 24) and 0xFF
                    rSum -= (removePx shr 16) and 0xFF
                    gSum -= (removePx shr 8) and 0xFF
                    bSum -= removePx and 0xFF

                    val addPx = buffer[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    aSum += (addPx ushr 24) and 0xFF
                    rSum += (addPx shr 16) and 0xFF
                    gSum += (addPx shr 8) and 0xFF
                    bSum += addPx and 0xFF
                }
            }
        }

        copy.setPixels(pixels, 0, w, 0, 0, w, h)
        return copy
    }
}
