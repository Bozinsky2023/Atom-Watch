package com.bozinsky.atomwatch

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos

/**
 * Paints the whole face. All coordinates are in the 466-unit space of the reference design;
 * the canvas is scaled to the real surface, so the result is sharp at any resolution.
 */
class FacePainter {
    enum class Zone { PHONE, MUSIC, SHORTCUT_LEFT, SHORTCUT_RIGHT, WEATHER, ALARM, BATTERY, HEART, STEPS, CITY, TIME }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var background: Bitmap? = null
    private var backgroundColor: LcdColor? = null

    fun drawInteractive(canvas: Canvas, size: Int, state: FaceState) {
        val bg = background?.takeIf { it.width == size && backgroundColor == state.color }
            ?: renderBackground(size, state.color).also { background = it; backgroundColor = state.color }
        canvas.drawBitmap(bg, 0f, 0f, null)
        canvas.save()
        canvas.scale(size / SIZE, size / SIZE)
        moon(canvas, state.moonPhase)
        lcd(canvas, state, INK, INK_SOFT, seconds = true)
        statusBar(canvas, state)
        canvas.restore()
    }

    /** Always-on display: characters in the panel colour on black, no bezel, no seconds, shifted to avoid burn-in. */
    fun drawAmbient(canvas: Canvas, size: Int, state: FaceState) {
        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.scale(size / SIZE, size / SIZE)
        val m = state.time.minute
        canvas.translate((m % 5 - 2) * 1.5f, (m / 5 % 5 - 2) * 1.5f)
        lcd(canvas, state, state.color.argb, state.color.argb, seconds = false)
        canvas.restore()
    }

    // ---------------------------------------------------------------- dynamic LCD content

    private fun lcd(canvas: Canvas, s: FaceState, ink: Int, soft: Int, seconds: Boolean) {
        val p = paint
        p.shader = null
        p.color = ink

        // Temperature, low and high
        bigTemperature(canvas, s.temperature)
        s.weather?.let { WeatherIcons.draw(canvas, it, p) }
        smallTemperature(canvas, s.low, 88f, 2f)
        smallTemperature(canvas, s.high, 155f, 2f)

        // Sunrise and sunset
        clock(canvas, s.sunrise, s.is24Hour, 131f)
        clock(canvas, s.sunset, s.is24Hour, 164f)

        // Battery
        StrokeFont.digits(canvas, "${s.battery.coerceIn(0, 100)}".padStart(3), 82.2f, 164f, 19.5f, 17f, 22f, 3.7f, p)

        // Date
        SegmentDigits.draw(canvas, "%02d".format(Locale.ROOT, s.time.dayOfMonth), 55.5f, 201f, .603f, .633f, 28f, p)
        StrokeFont.text(canvas, DAYS[s.time.dayOfWeek.value - 1], 106.2f, 206f, 14f, 15.2f, 2.4f, 1.8f, p, maxWidth = 57.8f)
        StrokeFont.text(canvas, MONTHS[s.time.monthValue - 1], 110.2f, 228f, 14f, 14.9f, 2.4f, 2f, p, maxWidth = 52f)

        // Time
        val hour = displayHour(s.time.hour, s.is24Hour)
        SegmentDigits.draw(canvas, "%02d".format(Locale.ROOT, hour), 171.5f, 200f, 1f, 1f, 46f, p)
        SegmentDigits.draw(canvas, "%02d".format(Locale.ROOT, s.time.minute), 284.5f, 200f, 1f, 1f, 46f, p)
        if (seconds) {
            SegmentDigits.draw(canvas, "%02d".format(Locale.ROOT, s.time.second), 374.5f, 201f, .603f, .633f, 27f, p)
        }
        p.color = soft
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 5.4f
        canvas.drawLine(268.3f, 215f, 267.2f, 229.5f, p)
        canvas.drawLine(266.3f, 242f, 265.2f, 256.5f, p)
        p.style = Paint.Style.FILL
        p.color = ink

        // Activity
        StrokeFont.digits(canvas, s.kcal?.let { "${it.coerceIn(0, 9999)}" } ?: "----", 67f, 315f, 14.6f, 14f, 17.1f, 3f, p)
        val km = s.km?.let { (it * 10).toInt().coerceIn(0, 999) }
        StrokeFont.digits(canvas, km?.let { "${it / 10}".padStart(2) } ?: " -", 198f, 341f, 15f, 14f, 16.8f, 3f, p)
        canvas.drawRect(232.8f, 351.2f, 235.6f, 354.6f, p)
        StrokeFont.digits(canvas, km?.let { "${it % 10}" } ?: "-", 237.2f, 341f, 14.3f, 14f, 17f, 3f, p)
        StrokeFont.digits(canvas, s.bpm?.let { "${it.coerceIn(0, 999)}".padStart(3) } ?: "---", 321f, 328f, 14.6f, 14f, 17.1f, 3f, p)
        SegmentDigits.draw(canvas, s.steps?.let { "${it.coerceIn(0, 99999)}".padStart(5) } ?: "-----", 145.5f, 363.2f, .73f, .75f, 34f, p)

        if (!seconds) staticLabels(canvas, ink, soft, withSeconds = false)
    }

    private fun bigTemperature(canvas: Canvas, t: Int?) {
        val text = t?.let { "${abs(it)}" } ?: "--"
        val x = 171.2f - (text.length - 1) * 41f
        StrokeFont.digits(canvas, text, x, 68f, 34.6f, 48f, 41f, 6.8f, paint, StrokeFont.Style.TALL)
        if (t != null && t < 0) canvas.drawRect(x - 20f, 89f, x - 6f, 95.8f, paint)
        ring(canvas, 217f, 79.2f, 9.1f, 3.6f)
    }

    private fun smallTemperature(canvas: Canvas, t: Int?, x: Float, stroke: Float) {
        val text = t?.let { "${abs(it)}" } ?: "--"
        val left = x + (2 - text.length) * 13f
        StrokeFont.digits(canvas, text, left, 132f, 11f, 15f, 13f, stroke, paint, StrokeFont.Style.TALL)
        if (t != null && t < 0) canvas.drawRect(left - 6f, 138.5f, left - 1.5f, 140.5f, paint)
        ring(canvas, x + 28.4f, 134.4f, 2.8f, 1.1f)
    }

    private fun ring(canvas: Canvas, cx: Float, cy: Float, outer: Float, stroke: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        canvas.drawCircle(cx, cy, outer - stroke / 2, paint)
        paint.style = Paint.Style.FILL
    }

    private fun clock(canvas: Canvas, t: LocalTime?, is24: Boolean, y: Float) {
        val hh = t?.let { "%02d".format(Locale.ROOT, displayHour(it.hour, is24)) } ?: "--"
        val mm = t?.let { "%02d".format(Locale.ROOT, it.minute) } ?: "--"
        StrokeFont.digits(canvas, hh, 292.2f, y, 19.6f, 17f, 22f, 3.7f, paint)
        StrokeFont.digits(canvas, mm, 343.2f, y, 19.6f, 17f, 22f, 3.7f, paint)
        canvas.drawRect(337.1f, y + 3f, 340.9f, y + 6.8f, paint)
        canvas.drawRect(337.1f, y + 11.2f, 340.9f, y + 15f, paint)
    }

    private fun statusBar(canvas: Canvas, s: FaceState) {
        val p = paint
        val pm = s.time.hour >= 12
        matrixText(canvas, "AM", 75.3f, if (!s.is24Hour && !pm) ON else OFF)
        matrixText(canvas, "PM", 104.3f, if (!s.is24Hour && pm) ON else OFF)
        matrixText(canvas, "24H", 134.2f, if (s.is24Hour) ON else OFF)

        city(canvas, s.city)

        // Alarm
        p.color = 0xFFE6E6E6.toInt()
        val a = s.alarm
        val hh = a?.let { "%02d".format(Locale.ROOT, displayHour(it.hour, s.is24Hour)) } ?: "--"
        val mm = a?.let { "%02d".format(Locale.ROOT, it.minute) } ?: "--"
        StrokeFont.digits(canvas, hh, 322.8f, 290f, 12.4f, 16.2f, 14f, 2f, p, StrokeFont.Style.ALARM)
        StrokeFont.digits(canvas, mm, 358.8f, 290f, 12.4f, 16.2f, 14f, 2f, p, StrokeFont.Style.ALARM)
        canvas.drawRect(351.8f, 293.9f, 354.1f, 296.2f, p)
        canvas.drawRect(351.8f, 300.9f, 354.1f, 303.2f, p)
    }

    /** Current city, centred between the two separators. */
    private fun city(canvas: Canvas, name: String?) {
        val p = paint
        p.color = 0xFFE6E6E6.toInt()
        val lines = CityLabel.lines(name ?: "---")
        val h = if (lines.size == 1) 11f else 8.6f
        val step = h + 3.4f
        var y = 297.2f - (h + step * (lines.size - 1)) / 2
        for (line in lines) {
            if (line.all(StrokeFont::supports)) {
                val stroke = if (lines.size == 1) 1.9f else 1.5f
                StrokeFont.text(canvas, line, 232.1f, y, h, 9.6f, stroke, 1.7f, p, maxWidth = 106f, center = true)
            } else {
                // Scripts the LCD lettering does not cover.
                p.style = Paint.Style.FILL
                p.textAlign = Paint.Align.CENTER
                p.textScaleX = 1f
                p.textSize = h * 1.35f
                p.textScaleX = minOf(1f, 106f / p.measureText(line))
                canvas.drawText(line, 232.1f, y + h, p)
                p.textScaleX = 1f
            }
            y += step
        }
    }

    /** Condensed bitmap lettering of the AM / PM / 24H indicators. */
    private fun matrixText(canvas: Canvas, s: String, x: Float, color: Int) {
        paint.color = color
        var cx = x
        for (c in s) {
            val rows = MATRIX.getValue(c)
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { i, dot ->
                    if (dot == '#') canvas.drawRect(cx + i, 290.6f + r, cx + i + 1.04f, 291.64f + r, paint)
                }
            }
            cx += rows[0].length + 1
        }
    }

    private fun moon(canvas: Canvas, phase: Double) {
        val cx = 232f; val cy = 23.8f; val r = 11.6f
        val p = paint
        p.color = 0xFF0C0E0C.toInt()
        canvas.drawCircle(cx, cy, r + .9f, p)
        p.color = 0xFF2B2C2B.toInt()
        canvas.drawCircle(cx, cy, r, p)

        // Lit part: half a disc on the lit side plus or minus the terminator ellipse.
        val waxing = phase < 0.5
        val k = cos(2 * Math.PI * phase).toFloat() // 1 = new, -1 = full
        val disc = RectF(cx - r, cy - r, cx + r, cy + r)
        val lit = Path().apply { arcTo(disc, if (waxing) -90f else 90f, 180f, true); close() }
        val ellipse = Path().apply { addOval(RectF(cx - r * abs(k), cy - r, cx + r * abs(k), cy + r), Path.Direction.CW) }
        lit.op(ellipse, if (k > 0) Path.Op.DIFFERENCE else Path.Op.UNION)
        canvas.save()
        canvas.clipPath(lit)
        p.color = 0xFF7C7E7C.toInt()
        canvas.drawCircle(cx, cy, r, p)
        canvas.restore()

        // Maria and craters
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        p.color = 0x55000000
        canvas.drawCircle(cx - 2.6f, cy + 1.6f, 4.4f, p)
        canvas.drawCircle(cx + 5.2f, cy - 4.6f, 3.4f, p)
        canvas.drawCircle(cx + 7f, cy + 3.4f, 2.4f, p)
        canvas.drawCircle(cx - 6.2f, cy - 5.4f, 2f, p)
        canvas.drawCircle(cx + 1.6f, cy + 8.2f, 1.8f, p)
        p.color = 0x40FFFFFF
        canvas.drawCircle(cx - 2.6f, cy + 1.2f, 2.5f, p)
        canvas.drawCircle(cx + 5.4f, cy - 5f, 1.3f, p)
        canvas.restore()
    }

    // ---------------------------------------------------------------- static artwork

    private fun renderBackground(size: Int, color: LcdColor): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        c.scale(size / SIZE, size / SIZE)
        val p = paint
        p.shader = null

        p.color = BEZEL
        c.drawCircle(233f, 233f, 233f, p)

        // LCD panel: fill, dot grid, inner shadow
        val panel = path(PANEL)
        c.save()
        c.clipPath(panel)
        p.color = color.argb
        c.drawRect(0f, 0f, SIZE, SIZE, p)
        p.color = dotColor(color.argb)
        for (iy in 0..46) for (ix in 0..46) c.drawCircle(4.55f + ix * 9.73f, 3.35f + iy * 9.73f, 1.75f, p)
        p.style = Paint.Style.STROKE
        p.color = 0x8C101810.toInt()
        p.strokeWidth = 9f
        p.maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(panel, p)
        // Shadows cast by the four buttons
        p.style = Paint.Style.FILL_AND_STROKE
        p.strokeWidth = 3f
        p.color = 0x90101810.toInt()
        for (b in BUTTONS) c.drawPath(path(b), p)
        p.maskFilter = null
        p.style = Paint.Style.FILL
        c.restore()

        // Buttons
        c.save()
        c.clipPath(Path().apply { addCircle(233f, 233f, 233f, Path.Direction.CW) })
        p.color = BEZEL
        for (b in BUTTONS) c.drawPath(roundedPath(b, 7f), p)
        glint(c, 110f, 37.5f, 116.8f, 57f, 104.5f, 39f)
        glint(c, 356f, 37.5f, 349.2f, 57f, 361.5f, 39f)
        glint(c, 38.5f, 357f, 60f, 350.8f, 43.5f, 364.8f)
        glint(c, 427.5f, 357f, 406f, 350.8f, 422.5f, 364.8f)
        c.restore()

        buttonText(c, "PHONE", 80.7f, 77.6f, -44f)
        buttonText(c, "MUSIC", 388.3f, 79.6f, 46.5f)
        p.color = 0xFFF4F7F0.toInt()
        for ((x, y) in LEFT_DOTS) c.drawCircle(x, y, 2.45f, p)
        for ((x, y) in LEFT_DOTS) c.drawCircle(466.7f - x, y + .6f, 2.45f, p)

        bezelMarks(c)

        // Status bar
        p.color = BEZEL
        c.drawRoundRect(RectF(66.4f, 283f, 398f, 311.6f), 4f, 4f, p)
        p.color = 0xFFC4C6CC.toInt()
        c.drawRect(172.9f, 284.2f, 174.9f, 309.8f, p)
        c.drawRect(289.4f, 284.2f, 291.4f, 309.8f, p)
        bell(c)

        staticLabels(c, INK, INK_SOFT, withSeconds = true)
        return bmp
    }

    /** Faint dots in a darker shade of the panel. */
    private fun dotColor(panel: Int) = Color.argb(
        0x24, (Color.red(panel) * .42f).toInt(), (Color.green(panel) * .42f).toInt(), (Color.blue(panel) * .42f).toInt(),
    )

    private fun staticLabels(c: Canvas, ink: Int, soft: Int, withSeconds: Boolean) {
        val p = paint
        p.color = ink
        // Separators
        c.drawRect(40f, 154.6f, 187.2f, 156f, p)
        c.drawRect(279.7f, 154.6f, 425.8f, 156f, p)

        p.color = soft
        StrokeFont.glyph(c, 'L', 51.2f, 134f, 8.8f, 13.5f, 1.5f, p)
        StrokeFont.glyph(c, 'O', 62f, 134f, 10.8f, 13.5f, 1.5f, p)
        StrokeFont.glyph(c, 'H', 124.2f, 134f, 12f, 13.5f, 1.7f, p)
        StrokeFont.glyph(c, 'I', 138.2f, 134f, 1.7f, 13.5f, 1.7f, p)
        StrokeFont.glyph(c, '%', 150.2f, 167f, 17.6f, 12f, 1.6f, p, radius = 2.2f)

        // Battery symbol
        c.drawRoundRect(RectF(57.4f, 166.2f, 69.8f, 182f), 1.8f, 1.8f, p)
        c.drawPath(path(floatArrayOf(58.4f, 167f, 61f, 164f, 66.2f, 164f, 68.8f, 167f)), p)

        sunIcon(c, 0f, up = true)
        sunIcon(c, 34f, up = false)

        p.color = ink
        val date = floatArrayOf(66.5f, 85.2f, 106f, 125f)
        "DATE".forEachIndexed { i, ch ->
            StrokeFont.glyph(c, ch, date[i], 255f, if (ch == 'A') 14.8f else 12.3f, 12f, 1.6f, p)
        }
        if (withSeconds) {
            StrokeFont.glyph(c, 'S', 374.5f, 254.2f, 15.5f, 12.9f, 1.9f, p)
            StrokeFont.glyph(c, 'e', 392f, 254.2f, 16.2f, 12.9f, 1.9f, p)
            StrokeFont.glyph(c, 'C', 410f, 254.2f, 15.2f, 12.9f, 1.9f, p)
        }

        p.color = soft
        StrokeFont.text(c, "KCAL", 65.8f, 335f, 10.7f, 9.4f, 1.4f, 1.4f, p)
        StrokeFont.glyph(c, 'B', 374.8f, 332f, 9f, 10.7f, 1.4f, p)
        StrokeFont.glyph(c, 'P', 385.4f, 332f, 8.8f, 10.7f, 1.4f, p)
        StrokeFont.glyph(c, 'M', 395.2f, 332f, 12.5f, 10.7f, 1.4f, p)
        p.color = ink
        StrokeFont.glyph(c, 'K', 256f, 342.8f, 11.2f, 11.2f, 2.1f, p)
        StrokeFont.glyph(c, 'M', 268.5f, 342.8f, 14.5f, 11.2f, 2.1f, p)

        // STEPS, reading upwards
        c.save()
        c.translate(314.8f, 409.3f)
        c.rotate(-90f)
        "STEPS".forEachIndexed { i, ch -> StrokeFont.glyph(c, ch, i * 9.27f, 0f, 8.1f, 9.4f, 1.7f, p) }
        c.restore()
    }

    private fun sunIcon(c: Canvas, dy: Float, up: Boolean) {
        val p = paint
        p.style = Paint.Style.FILL
        c.drawArc(RectF(394.6f, 133.4f + dy, 407.2f, 146f + dy), 180f, 180f, true, p)
        c.drawRect(390.2f, 138.5f + dy, 411.5f, 139.9f + dy, p)
        c.drawRect(393.2f, 142.9f + dy, 408.8f, 144.6f + dy, p)
        c.drawRect(397f, 147f + dy, 404.8f, 148.7f + dy, p)
        for (deg in intArrayOf(-160, -125, -90, -55, -20)) {
            val a = Math.toRadians(deg.toDouble())
            c.drawCircle(400.9f + 9.4f * cos(a).toFloat(), 139.4f + dy + 9.4f * kotlin.math.sin(a).toFloat(), .85f, p)
        }
        val tip = if (up) 131.2f else 181.2f
        val foot = if (up) 139f else 173.8f
        c.drawPath(path(floatArrayOf(417.5f, tip, 420.3f, foot, 414.7f, foot)), p)
    }

    private fun bell(c: Canvas) {
        val p = paint
        p.color = 0xFFB5B7B5.toInt()
        c.drawPath(Path().apply {
            moveTo(308.1f, 288f)
            cubicTo(309.3f, 288f, 309.6f, 289.4f, 310.2f, 290.8f)
            cubicTo(313.2f, 292.2f, 313.9f, 294.6f, 313.9f, 297.2f)
            cubicTo(313.9f, 300.4f, 314.6f, 301.6f, 315.8f, 303.2f)
            lineTo(300.3f, 303.2f)
            cubicTo(301.5f, 301.6f, 302.3f, 300.4f, 302.3f, 297.2f)
            cubicTo(302.3f, 294.6f, 303f, 292.2f, 306f, 290.8f)
            cubicTo(306.6f, 289.4f, 306.9f, 288f, 308.1f, 288f)
            close()
        }, p)
        c.drawArc(RectF(305.8f, 301.2f, 310.4f, 306.9f), 0f, 180f, true, p)
    }

    private fun bezelMarks(c: Canvas) {
        val p = paint
        p.color = GREY
        val moon = floatArrayOf(162f, 177f, 189.3f, 202f)
        "MOON".forEachIndexed { i, ch -> StrokeFont.glyph(c, ch, moon[i], 18.7f, if (ch == 'M') 13f else 10.8f, 9.2f, 1.8f, p) }
        val phase = floatArrayOf(250f, 261.2f, 272.5f, 284.7f, 295.7f)
        "PHASE".forEachIndexed { i, ch -> StrokeFont.glyph(c, ch, phase[i], 18.7f, if (ch == 'A') 11.2f else 9.4f, 9.2f, 1.8f, p) }

        StrokeFont.glyph(c, 'S', 221.2f, 425.8f, 10.5f, 9.2f, 1.9f, p)
        StrokeFont.glyph(c, 'O', 233.8f, 425.8f, 10.3f, 9.2f, 1.9f, p)
        rotated(c, 21.1f, 230.6f) {
            StrokeFont.glyph(c, 'S', -11.4f, -4.9f, 10.4f, 9.8f, 1.9f, p)
            StrokeFont.glyph(c, 'O', 1.2f, -4.9f, 10.2f, 9.8f, 1.9f, p)
        }
        StrokeFont.glyph(c, 'N', 437.2f, 227f, 11.5f, 9.2f, 1.9f, p)

        p.color = CYAN
        StrokeFont.glyph(c, 'F', 25.8f, 153.2f, 10.4f, 9.8f, 2.5f, p)
        StrokeFont.glyph(c, 'F', 333.3f, 417.2f, 10.6f, 9.8f, 2.5f, p)
        p.color = RED
        StrokeFont.glyph(c, 'E', 28f, 297f, 10.2f, 9.8f, 2.5f, p)
        StrokeFont.glyph(c, 'S', 124f, 417.2f, 10.5f, 9.8f, 2.5f, p)
        StrokeFont.glyph(c, 'H', 430.8f, 156.2f, 10.2f, 9.8f, 2.5f, p)
        StrokeFont.glyph(c, 'L', 428f, 294f, 10f, 9.8f, 2.5f, p)

        // Bolt, heart and step chart
        p.color = GREY
        c.drawPath(path(floatArrayOf(30.8f, 313f, 34.9f, 325.8f, 31f, 325f, 30.2f, 334f, 25.1f, 320.2f, 29.4f, 321.4f)), p)
        c.drawPath(Path().apply {
            moveTo(435.2f, 330f)
            cubicTo(431f, 326f, 427f, 324f, 427f, 320.3f)
            cubicTo(427f, 316f, 432.6f, 314.6f, 435.1f, 318.2f)
            cubicTo(437.6f, 314.6f, 443.1f, 316f, 443.1f, 320.3f)
            cubicTo(443.1f, 324f, 439.2f, 326f, 435.2f, 330f)
            close()
        }, p)
        p.color = BEZEL
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        c.drawPath(Path().apply {
            moveTo(430f, 322.4f); lineTo(433.4f, 322f); lineTo(434.7f, 320.4f)
            lineTo(436.6f, 323.8f); lineTo(438.1f, 321.6f); lineTo(439.8f, 321.4f)
        }, p)
        p.style = Paint.Style.FILL
        p.color = GREY
        for ((x, y) in listOf(222.6f to 452.4f, 227.8f to 447.4f, 233f to 452.4f, 238.1f to 447.4f)) {
            c.drawRect(x, y, x + 5f, y + 5f, p)
        }
    }

    private inline fun rotated(c: Canvas, cx: Float, cy: Float, block: () -> Unit) {
        c.save()
        c.translate(cx, cy)
        c.rotate(90f)
        block()
        c.restore()
    }

    private fun buttonText(c: Canvas, s: String, cx: Float, cy: Float, angle: Float) {
        c.save()
        c.translate(cx, cy)
        c.rotate(angle)
        paint.color = 0xFFF0F2F0.toInt()
        StrokeFont.text(c, s, 0f, -4.4f, 8.8f, 9.1f, 2.2f, 1.9f, paint, center = true)
        c.restore()
    }

    /** Bright bevel at the outer corner of a button, fading from the rim inwards. */
    private fun glint(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
        paint.shader = LinearGradient(x0, y0, x1, y1, 0xFFB4B4BC.toInt(), 0x30B4B4BC, Shader.TileMode.CLAMP)
        c.drawPath(path(floatArrayOf(x0, y0, x1, y1, x2, y2)), paint)
        paint.shader = null
    }

    private fun path(p: FloatArray) = Path().apply {
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        close()
    }

    private fun roundedPath(p: FloatArray, r: Float): Path {
        val n = p.size / 2
        val out = Path()
        for (i in 0 until n) {
            val a = (i + n - 1) % n; val b = (i + 1) % n
            fun toward(j: Int): Pair<Float, Float> {
                val dx = p[2 * j] - p[2 * i]; val dy = p[2 * j + 1] - p[2 * i + 1]
                val l = kotlin.math.hypot(dx, dy)
                val k = minOf(r, l / 2) / l
                return p[2 * i] + dx * k to p[2 * i + 1] + dy * k
            }
            val (ax, ay) = toward(a); val (bx, by) = toward(b)
            if (i == 0) out.moveTo(ax, ay) else out.lineTo(ax, ay)
            out.quadTo(p[2 * i], p[2 * i + 1], bx, by)
        }
        out.close()
        return out
    }

    companion object {
        const val SIZE = 466f
        private const val BEZEL = 0xFF181C18.toInt()
        private const val INK = 0xFF020302.toInt()
        private const val INK_SOFT = 0xFF1C201C.toInt()
        private const val GREY = 0xFF686C68.toInt()
        private const val CYAN = 0xFF18B4E4.toInt()
        private const val RED = 0xFFE6202E.toInt()
        private const val ON = 0xFFC0C2C4.toInt()
        private const val OFF = 0xFF6E706E.toInt()

        private val DAYS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
        private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

        private val PANEL = floatArrayOf(
            150f, 39.5f, 317f, 39.5f, 335f, 51f, 351f, 52f, 410f, 109f, 426f, 122.5f, 426f, 178f, 433f, 188f,
            433f, 277f, 421f, 294f, 420f, 340f, 410f, 349.5f, 349.5f, 407.5f, 335f, 409.5f, 319f, 420f,
            147.5f, 420f, 131f, 409f, 117f, 407.5f, 56f, 349.5f, 45.5f, 340f, 45f, 294f, 34f, 277.5f,
            34f, 188f, 39.5f, 179f, 39.5f, 125f, 50f, 107.5f, 117.5f, 52f, 131f, 51f,
        )

        // Buttons extend past the rim and are clipped to it.
        private val BUTTONS = listOf(
            floatArrayOf(108f, 30f, 118.2f, 64f, 73f, 110f, 63f, 112.2f, 42f, 103.5f, 20f, 100f, 60f, 30f),
            floatArrayOf(358f, 30f, 347.8f, 64f, 393f, 110f, 403f, 112.2f, 424f, 103.5f, 446f, 100f, 406f, 30f),
            floatArrayOf(30f, 359.5f, 58f, 350f, 73f, 349f, 118f, 393f, 116.5f, 410f, 116f, 440f, 30f, 440f),
            floatArrayOf(436f, 359.5f, 408f, 350f, 393f, 349f, 348f, 393f, 349.5f, 410f, 350f, 440f, 436f, 440f),
        )

        private val LEFT_DOTS = listOf(
            75.4f to 373f, 69.5f to 378.7f, 81.6f to 379f, 75.6f to 384.9f,
            87.5f to 384.9f, 81.6f to 390.8f, 93.4f to 390.9f, 87.7f to 396.8f,
        )

        // One character per design unit, 14 rows tall.
        private val MATRIX: Map<Char, List<String>> = mapOf(
            'A' to m("..#####..", ".#######.", "###...###", "###...###", "###...###", "###...###", "#########", "#########", "###...###", "###...###", "###...###", "###...###", "###...###", "###...###"),
            'P' to m("#######..", "########.", "###...###", "###...###", "###...###", "###...###", "########.", "#######..", "###......", "###......", "###......", "###......", "###......", "###......"),
            'M' to m("###.......###", "###.......###", "####.....####", "#####...#####", "######.######", "###.#####.###", "###..###..###", "###...#...###", "###.......###", "###.......###", "###.......###", "###.......###", "###.......###", "###.......###"),
            '2' to m("#######..", "########.", "......###", "......###", "......###", ".....####", ".#######.", "#######..", "###......", "###......", "###......", "###......", "#########", "#########"),
            '4' to m("###...###", "###...###", "###...###", "###...###", "####..###", ".########", "..#######", "...######", "......###", "......###", "......###", "......###", "......###", "......###"),
            'H' to m("###...###", "###...###", "###...###", "###...###", "###...###", "#########", "#########", "#########", "###...###", "###...###", "###...###", "###...###", "###...###", "###...###"),
        )

        private fun m(vararg rows: String) = rows.toList()

        fun displayHour(hour: Int, is24: Boolean) = if (is24) hour else (hour + 11) % 12 + 1

        /** Maps a touch in surface pixels to the control under it. */
        fun zoneAt(px: Int, py: Int, size: Int): Zone? {
            val x = px * SIZE / size
            val y = py * SIZE / size
            return when {
                x + y < 196f -> Zone.PHONE
                (SIZE - x) + y < 196f -> Zone.MUSIC
                x + (SIZE - y) < 186f -> Zone.SHORTCUT_LEFT
                (SIZE - x) + (SIZE - y) < 186f -> Zone.SHORTCUT_RIGHT
                x in 120f..335f && y in 58f..124f -> Zone.WEATHER
                x in 45f..190f && y in 158f..190f -> Zone.BATTERY
                x in 162f..428f && y in 196f..274f -> Zone.TIME
                x in 290f..400f && y in 280f..315f -> Zone.ALARM
                x in 174f..290f && y in 280f..315f -> Zone.CITY
                x in 312f..415f && y in 320f..350f -> Zone.HEART
                x in 130f..330f && y in 358f..418f -> Zone.STEPS
                else -> null
            }
        }
    }
}
