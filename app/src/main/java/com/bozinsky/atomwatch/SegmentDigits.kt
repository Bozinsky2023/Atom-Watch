package com.bozinsky.atomwatch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Slanted seven-segment digits. Coordinates are those of the large clock digits (66 units tall). */
object SegmentDigits {
    private fun poly(vararg p: Float) = Path().apply {
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        close()
    }

    private val segments: Map<Char, Path> = mapOf(
        'a' to poly(0f, 0f, 28f, 0f, 22f, 10f, 8.5f, 10f),
        'b' to poly(31.7f, .5f, 35.2f, 4f, 34.6f, 26f, 30.2f, 29.2f, 22.5f, 24.8f, 22.9f, 14f),
        'c' to poly(30.3f, 32.2f, 33.3f, 34.6f, 31.6f, 59.5f, 29.2f, 63f, 25.2f, 65.8f, 20.4f, 54f, 21f, 37.6f),
        'd' to poly(-6.5f, 60.8f, 6.7f, 55f, 18.8f, 55f, 23f, 66f, -2.6f, 66f),
        'e' to poly(-1.2f, 32.5f, 6.8f, 37.3f, 6.1f, 51.8f, -6.4f, 57.4f, -5.1f, 36.2f),
        'f' to poly(-2.5f, 3.8f, 8.4f, 12.3f, 7.8f, 24.8f, -.8f, 29f, -4.6f, 26.2f),
        'g' to poly(1f, 31f, 7.2f, 26.4f, 23.2f, 26.4f, 27.3f, 30.4f, 20.6f, 36f, 7.2f, 36f),
    )

    private val lit = mapOf(
        '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc",
        '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g",
    )

    /** [x] is the left end of the top segment; consecutive digits are [pitch] apart. */
    fun draw(canvas: Canvas, s: String, x: Float, y: Float, sx: Float, sy: Float, pitch: Float, paint: Paint) {
        paint.style = Paint.Style.FILL
        s.forEachIndexed { i, c ->
            canvas.save()
            canvas.translate(x + i * pitch, y)
            canvas.scale(sx, sy)
            lit[c]?.forEach { canvas.drawPath(segments.getValue(it), paint) }
            canvas.restore()
        }
    }
}
