package com.bozinsky.atomwatch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.hypot
import kotlin.math.min

/**
 * Squared constant-stroke lettering. Every glyph is a set of polylines on a unit box (0,0 = top left),
 * stretched to the requested box; corners are rounded unless the point is marked with `*`.
 */
object StrokeFont {
    private class Pt(val x: Float, val y: Float, val sharp: Boolean)
    private class Line(val points: List<Pt>, val closed: Boolean)

    /** Digits with the taller, diagonal-necked shapes used by temperatures and the alarm. */
    enum class Style { WIDE, TALL, ALARM }

    private val base: Map<Char, List<Line>> = mapOf(
        '0' to "0,0 1,0 1,1 0,1 z",
        '1' to "0,0 1,0* 1,1",
        '2' to "0,0 1,0 1,.5 0,.5 0,1* 1,1",
        '3' to "0,0 1,0 1,.5 .2,.5 | .2,.5 1,.5 1,1 0,1",
        '4' to ".76,1 .76,0* 0,.7* 1,.7",
        '5' to "1,0 0,0* 0,.44 1,.44 1,1 0,1",
        '6' to "1,0 0,0 0,1 1,1 1,.44 0,.44",
        '7' to "0,0 1,0 1,.2 .3,1",
        '8' to "0,0 1,0 1,.5 0,.5 z | 0,.5 1,.5 1,1 0,1 z",
        '9' to "1,.56 0,.56 0,0 1,0 1,1 0,1",
        '-' to ".1,.5 .9,.5",
        '%' to "0,0 .34,0 .34,.42 0,.42 z | .66,.58 1,.58 1,1 .66,1 z | .86,0 .14,1",
        'A' to "0,1 .5,0* 1,1 | .2,.68 .8,.68",
        'B' to "0,.48 .94,.48 .94,0 0,0* 0,1* 1,1 1,.48 .8,.48",
        'C' to "1,0 0,0 0,1 1,1",
        'D' to "0,0* 1,0 1,1 0,1* z",
        'E' to "1,0 0,0 0,1 1,1 | 0,.5 .92,.5",
        'F' to "1,0 0,0 0,1 | 0,.5 .92,.5",
        'G' to "1,0 0,0 0,1 1,1 1,.5 .55,.5",
        'H' to "0,0 0,1 | 1,0 1,1 | 0,.5 1,.5",
        'I' to ".5,0 .5,1",
        'J' to "1,0 1,1 0,1 0,.72",
        'K' to "0,0 0,1 | 1,0 .36,.5* 1,1 | 0,.5 .36,.5",
        'L' to "0,0 0,1 1,1",
        'M' to "0,1 0,0* .5,.72* 1,0* 1,1",
        'N' to "0,1 0,0* 1,1* 1,0",
        'O' to "0,0 1,0 1,1 0,1 z",
        'P' to "0,1 0,0* 1,0 1,.62 0,.62",
        'R' to "0,1 0,0* 1,0 1,.6 0,.6 | .5,.6 1,1",
        'S' to "1,0 0,0 0,.48 1,.48 1,1 0,1",
        'T' to "0,0 1,0 | .5,0 .5,1",
        'U' to "0,0 0,1 1,1 1,0",
        'V' to "0,0 .5,1* 1,0",
        'W' to "0,0 .26,1* .5,.08* .74,1* 1,0",
        'X' to "0,0 1,1 | 1,0 0,1",
        'Y' to "0,0 .5,.5* 1,0 | .5,.5 .5,1",
        'Q' to "0,0 1,0 1,1 0,1 z | .6,.62 1,1",
        'Z' to "0,0 1,0* 0,1* 1,1",
        '\'' to ".5,0 .5,.22",
        '.' to ".5,1 .5,1.01",
        'e' to "1,1 0,1 0,0 1,0 1,.52 0,.52",
    ).mapValues { parse(it.value) }

    private val tall: Map<Char, List<Line>> = mapOf(
        '2' to "0,.2 0,0 1,0 1,.42 0,.7* 0,1* 1,1",
        '3' to "0,.2 0,0 1,0 1,.47 .3,.47 | .3,.47 1,.47 1,1 0,1 0,.8",
        '5' to ".9,0 0,0* 0,.43 1,.43 1,1 0,1 0,.79",
        '7' to "0,0 1,0* 1,.2 .3,.78 .3,1",
    ).mapValues { parse(it.value) }

    private val alarm: Map<Char, List<Line>> = tall + mapOf(
        '0' to parse("0,0 1,0 1,1 0,1 z | .06,.2 .94,.8"),
    )

    private val widths = mapOf('W' to 1.6f, 'M' to 1.2f, 'N' to 1.06f, ' ' to .55f, '-' to .6f)
    private const val THIN = "I'."

    private fun parse(spec: String): List<Line> = spec.split("|").map { part ->
        val tokens = part.trim().split(" ")
        val closed = tokens.last() == "z"
        Line(tokens.filter { it != "z" }.map { t ->
            val (x, y) = t.removeSuffix("*").split(",")
            Pt(x.toFloat(), y.toFloat(), t.endsWith("*"))
        }, closed)
    }

    fun supports(c: Char) = c == ' ' || c in base

    /** Draws one glyph so that its ink exactly fills the box x, y, w, h. */
    fun glyph(
        canvas: Canvas, c: Char, x: Float, y: Float, w: Float, h: Float,
        stroke: Float, paint: Paint, radius: Float = h * 0.24f, style: Style = Style.WIDE,
    ) {
        val lines = when (style) {
            Style.WIDE -> base[c]
            Style.TALL -> tall[c] ?: base[c]
            Style.ALARM -> alarm[c] ?: base[c]
        } ?: return
        val path = Path()
        val ox = x + stroke / 2
        val oy = y + stroke / 2
        for (line in lines) {
            append(path, line, { ox + it * (w - stroke) }, { oy + it * (h - stroke) }, radius)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.SQUARE
        paint.strokeJoin = Paint.Join.MITER
        paint.strokeMiter = 10f
        canvas.save()
        canvas.clipRect(x, y, x + w, y + h)
        canvas.drawPath(path, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
    }

    private inline fun append(path: Path, line: Line, px: (Float) -> Float, py: (Float) -> Float, radius: Float) {
        val pts = line.points
        val n = pts.size
        val xs = FloatArray(n) { px(pts[it].x) }
        val ys = FloatArray(n) { py(pts[it].y) }
        if (line.closed) {
            path.moveTo((xs[n - 1] + xs[0]) / 2, (ys[n - 1] + ys[0]) / 2)
        } else {
            path.moveTo(xs[0], ys[0])
        }
        val corners = if (line.closed) 0 until n else 1 until n - 1
        for (i in corners) {
            val a = (i + n - 1) % n
            val b = (i + 1) % n
            if (pts[i].sharp) {
                path.lineTo(xs[i], ys[i])
                continue
            }
            val inX = xs[i] - xs[a]; val inY = ys[i] - ys[a]
            val outX = xs[b] - xs[i]; val outY = ys[b] - ys[i]
            val inL = hypot(inX, inY); val outL = hypot(outX, outY)
            val r = min(radius, min(inL, outL) / 2)
            path.lineTo(xs[i] - inX / inL * r, ys[i] - inY / inL * r)
            // Cubic approximation of a circular corner.
            val k = 0.45f * r
            path.cubicTo(
                xs[i] - inX / inL * k, ys[i] - inY / inL * k,
                xs[i] + outX / outL * k, ys[i] + outY / outL * k,
                xs[i] + outX / outL * r, ys[i] + outY / outL * r,
            )
        }
        if (line.closed) path.close() else path.lineTo(xs[n - 1], ys[n - 1])
    }

    private fun widthOf(c: Char, em: Float, stroke: Float) =
        if (c in THIN) stroke else (widths[c] ?: 1f) * em

    /** Proportional text; [em] is the width of a normal letter. */
    fun text(
        canvas: Canvas, s: String, x: Float, y: Float, h: Float, em: Float, stroke: Float,
        gap: Float, paint: Paint, maxWidth: Float = Float.MAX_VALUE, center: Boolean = false,
        radius: Float = h * 0.24f,
    ) {
        val natural = s.sumOf { widthOf(it, em, stroke).toDouble() }.toFloat()
        val gaps = gap * (s.length - 1)
        val k = min(1f, (maxWidth - gaps) / natural)
        var cx = if (center) x - (natural * k + gaps) / 2 else x
        for (c in s) {
            val w = widthOf(c, em, stroke) * k
            glyph(canvas, c, cx, y, w, h, stroke, paint, radius)
            cx += w + gap
        }
    }

    /** Fixed-pitch digits; a "1" is centred in its cell as on a real LCD. */
    fun digits(
        canvas: Canvas, s: String, x: Float, y: Float, w: Float, h: Float, pitch: Float,
        stroke: Float, paint: Paint, style: Style = Style.WIDE,
    ) {
        s.forEachIndexed { i, c ->
            if (c == '1') {
                val w1 = stroke * 1.7f
                glyph(canvas, c, x + i * pitch + (w - w1) / 2, y, w1, h, stroke, paint)
            } else {
                glyph(canvas, c, x + i * pitch, y, w, h, stroke, paint, style = style)
            }
        }
    }
}
