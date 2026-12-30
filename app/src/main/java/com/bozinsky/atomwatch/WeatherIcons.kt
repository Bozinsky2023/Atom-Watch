package com.bozinsky.atomwatch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Weather glyphs, drawn in the box 267..325 x 65..121 of the 466-unit design. */
object WeatherIcons {
    private const val STROKE = 4.6f

    fun draw(canvas: Canvas, kind: WeatherKind, paint: Paint) {
        stroke(paint)
        when (kind) {
            WeatherKind.CLEAR_DAY -> sun(canvas, 296f, 93f, 12f, 8, paint)
            WeatherKind.CLEAR_NIGHT -> moon(canvas, 296f, 93f, 21f, paint)
            WeatherKind.PARTLY_DAY -> { partly(canvas, paint, day = true) }
            WeatherKind.PARTLY_NIGHT -> { partly(canvas, paint, day = false) }
            WeatherKind.CLOUDY -> closedCloud(canvas, 0f, paint)
            WeatherKind.FOG -> {
                openCloud(canvas, paint)
                canvas.drawLine(280f, 108f, 313f, 108f, paint)
                canvas.drawLine(286f, 117f, 307f, 117f, paint)
            }
            WeatherKind.RAIN -> {
                openCloud(canvas, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(285.9f, 100.4f, 2.8f, paint)
                canvas.drawCircle(306.4f, 100.4f, 2.8f, paint)
                canvas.drawCircle(296.1f, 118f, 2.9f, paint)
                drop(canvas, 296.1f, 99.3f, paint)
                drop(canvas, 285.7f, 108.4f, paint)
                drop(canvas, 306.4f, 108.4f, paint)
            }
            WeatherKind.SNOW -> {
                openCloud(canvas, paint)
                paint.strokeWidth = 1.9f
                flake(canvas, 286.5f, 105f, paint)
                flake(canvas, 306f, 105f, paint)
                flake(canvas, 296.2f, 115f, paint)
            }
            WeatherKind.THUNDER -> {
                openCloud(canvas, paint)
                paint.style = Paint.Style.FILL
                canvas.drawPath(Path().apply {
                    moveTo(299f, 95f); lineTo(287f, 110f); lineTo(294.5f, 110f)
                    lineTo(291f, 122f); lineTo(304.5f, 105.5f); lineTo(296.8f, 105.5f); close()
                }, paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    private fun stroke(paint: Paint) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
    }

    /** The outline with an open bottom, as in the reference design. */
    private fun openCloud(canvas: Canvas, paint: Paint) {
        paint.strokeCap = Paint.Cap.BUTT
        canvas.drawArc(RectF(270f, 68f, 308.4f, 106.4f), 134f, 207f, false, paint)
        canvas.drawArc(RectF(299f, 83.3f, 322.4f, 106.7f), -112f, 168f, false, paint)
        paint.strokeCap = Paint.Cap.ROUND
    }

    private fun closedCloud(canvas: Canvas, dy: Float, paint: Paint) {
        canvas.drawPath(Path().apply {
            moveTo(281f, 114f + dy)
            arcTo(RectF(269.5f, 91f + dy, 292.5f, 114f + dy), 90f, 135f)
            arcTo(RectF(277f, 74f + dy, 307f, 104f + dy), 190f, 145f)
            arcTo(RectF(297f, 88f + dy, 323f, 114f + dy), 265f, 185f)
            close()
        }, paint)
    }

    private fun partly(canvas: Canvas, paint: Paint, day: Boolean) {
        // Sun or moon peeking out from behind the cloud's upper right shoulder.
        val cloud = Path().apply {
            addCircle(281f, 105f, 14f, Path.Direction.CW)
            addCircle(292f, 91.5f, 17.5f, Path.Direction.CW)
            addCircle(310f, 103.5f, 16f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipOutPath(cloud)
        if (day) sun(canvas, 309f, 82f, 8.5f, 8, paint) else moon(canvas, 312f, 80f, 13f, paint)
        canvas.restore()
        stroke(paint)
        closedCloud(canvas, 4f, paint)
    }

    private fun sun(canvas: Canvas, cx: Float, cy: Float, r: Float, rays: Int, paint: Paint) {
        canvas.drawCircle(cx, cy, r, paint)
        for (i in 0 until rays) {
            val a = 2 * Math.PI * i / rays
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            canvas.drawLine(cx + dx * (r + 7f), cy + dy * (r + 7f), cx + dx * (r + 12.5f), cy + dy * (r + 12.5f), paint)
        }
    }

    private fun moon(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val disc = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val bite = Path().apply { addCircle(cx + r * .52f, cy - r * .34f, r * .84f, Path.Direction.CW) }
        canvas.drawPath(Path().apply { op(disc, bite, Path.Op.DIFFERENCE) }, paint)
    }

    private fun drop(canvas: Canvas, cx: Float, top: Float, paint: Paint) {
        canvas.drawPath(Path().apply {
            moveTo(cx, top)
            cubicTo(cx + 1.2f, top + 2.4f, cx + 3.4f, top + 3.6f, cx + 3.4f, top + 5.9f)
            arcTo(RectF(cx - 3.4f, top + 2.4f, cx + 3.4f, top + 9.2f), 0f, 180f)
            cubicTo(cx - 3.4f, top + 3.6f, cx - 1.2f, top + 2.4f, cx, top)
            close()
        }, paint)
    }

    private fun flake(canvas: Canvas, cx: Float, cy: Float, paint: Paint) {
        for (i in 0 until 3) {
            val a = Math.PI * i / 3 + Math.PI / 2
            val dx = cos(a).toFloat() * 4.6f
            val dy = sin(a).toFloat() * 4.6f
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, paint)
        }
    }
}
