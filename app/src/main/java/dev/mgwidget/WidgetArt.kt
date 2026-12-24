package dev.mgwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface

/**
 * Draws the widget's car: the same transparent photo as the Home screen (car faces left), with the
 * battery % floating above the bonnet and the range above the boot. Everything else is transparent.
 *
 * Coordinates are in the photo's own pixels (car_im6_side.png is 800x285); [HEADROOM] extra pixels are
 * added above the car for the text, and the whole thing is drawn at [SCALE] so the text stays sharp.
 */
object WidgetArt {
    private const val SRC_W = 800f
    private const val SRC_H = 285f
    private const val HEADROOM = 70f
    private const val SCALE = 1.5f

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val SKY_STEEL = 0xFF8DB4D6.toInt()
    private const val CALIPER = 0xFFF26A1B.toInt()
    private const val SHADOW = 0xB0000000.toInt()

    // Light, wide numerals with a medium-weight unit: a cleaner look than the bold system default.
    private val numberFace: Typeface = Typeface.create(Typeface.SANS_SERIF, 300, false)
    private val unitFace: Typeface = Typeface.create(Typeface.SANS_SERIF, 500, false)

    fun render(context: Context, socPercent: Int?, rangeKm: Double?, miles: Boolean): Bitmap {
        val out = Bitmap.createBitmap((SRC_W * SCALE).toInt(), ((SRC_H + HEADROOM) * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.scale(SCALE, SCALE)

        val car = BitmapFactory.decodeResource(context.resources, R.drawable.car_im6_side)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(car, Rect(0, 0, car.width, car.height), android.graphics.RectF(0f, HEADROOM, SRC_W, HEADROOM + SRC_H), paint)
        car.recycle()

        // Battery: centred over the bonnet (the clear area left of the windscreen), orange when low.
        val soc = socPercent?.toString() ?: "--"
        val socColor = if (socPercent != null && socPercent <= 20) CALIPER else WHITE
        drawValue(canvas, soc, "%", centreX = 135f, baseline = HEADROOM + 78f, numberSize = 76f, numberColor = socColor)

        // Range: over the boot, right-aligned so it stays clear of the sloping roof.
        val range = rangeKm?.let { "%.0f".format(if (miles) it / Units.KM_PER_MILE else it) } ?: "--"
        drawValue(
            canvas, range, if (miles) "mi" else "km", rightX = 792f, baseline = HEADROOM + 40f,
            numberSize = 64f, numberColor = WHITE,
        )
        return out
    }

    /** "78%" style: a big light number followed by a smaller unit, sitting on the same baseline. */
    private fun drawValue(
        canvas: Canvas,
        number: String,
        unit: String,
        baseline: Float,
        numberSize: Float,
        numberColor: Int,
        centreX: Float? = null,
        rightX: Float? = null,
    ) {
        val num = textPaint(numberFace, numberSize, numberColor).apply { letterSpacing = -0.02f }
        val unitPaint = textPaint(unitFace, numberSize * 0.42f, SKY_STEEL).apply { letterSpacing = 0.04f }
        val gap = numberSize * 0.06f
        val width = num.measureText(number) + gap + unitPaint.measureText(unit)
        val left = when {
            rightX != null -> rightX - width
            centreX != null -> centreX - width / 2
            else -> 0f
        }.coerceAtLeast(4f)
        canvas.drawText(number, left, baseline, num)
        canvas.drawText(unit, left + num.measureText(number) + gap, baseline, unitPaint)
    }

    private fun textPaint(face: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = size
        this.color = color
        setShadowLayer(6f, 0f, 2f, SHADOW)
    }
}
