package com.truno.copyid.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

data class WatermarkParams(
    val recipient: String,
    val purpose: String,
    val date: String,
    val labelFor: String = "Voor",
    val labelPurpose: String = "Doel",
    val labelDate: String = "Datum",
) {
    val isValid: Boolean get() = recipient.isNotBlank() && purpose.isNotBlank() && date.isNotBlank()
}

object ImageRenderer {

    /** Flattens redaction boxes and the watermark into a new bitmap. The source is left untouched. */
    fun renderFinal(source: Bitmap, redactions: List<NormRect>, watermark: WatermarkParams): Bitmap {
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val w = result.width.toFloat()
        val h = result.height.toFloat()
        drawRedactions(canvas, 0f, 0f, w, h, redactions)
        Watermark.draw(canvas, 0f, 0f, w, h, watermark)
        return result
    }

    fun drawRedactions(
        canvas: Canvas, x: Float, y: Float, w: Float, h: Float,
        redactions: List<NormRect>,
        paint: Paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
    ) {
        for (r in redactions) {
            canvas.drawRect(x + r.left * w, y + r.top * h, x + r.right * w, y + r.bottom * h, paint)
        }
    }
}

/**
 * Draws the diagonal, tiled watermark and the solid summary band. All coordinates are in the
 * local pixel space [0..w] x [0..h]; the canvas is clipped and restored before returning.
 */
object Watermark {

    fun draw(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, params: WatermarkParams) {
        if (w <= 4f || h <= 4f) return
        val save = canvas.save()
        canvas.clipRect(x, y, x + w, y + h)
        canvas.translate(x, y)
        drawTiles(canvas, w, h, params)
        drawBand(canvas, w, h, params)
        canvas.restoreToCount(save)
    }

    private fun drawTiles(canvas: Canvas, w: Float, h: Float, params: WatermarkParams) {
        val text = buildString {
            append(params.labelFor.uppercase(Locale.ROOT)).append(": ")
            append(params.recipient.uppercase(Locale.ROOT).trim())
            append("  \u2022  ").append(params.labelPurpose.uppercase(Locale.ROOT)).append(": ")
            append(params.purpose.uppercase(Locale.ROOT).trim())
            append("  \u2022  ").append(params.labelDate.uppercase(Locale.ROOT)).append(": ")
            append(params.date)
        }
        val textSize = max(w / 46f, 10f)
        val typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, textSize / 16f)
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(125, 255, 255, 255)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
            color = Color.argb(100, 16, 42, 84)
        }
        val textWidth = fill.measureText(text)
        val stepX = textWidth + textSize * 2.2f
        val stepY = textSize * 4.4f
        val half = hypot(w, h) / 2f

        canvas.save()
        canvas.translate(w / 2f, h / 2f)
        canvas.rotate(-30f)
        var row = 0
        var baseline = -half - stepY
        while (baseline <= half + stepY) {
            val phase = if (row % 2 == 0) 0f else stepX / 2f
            var startX = -half - stepX + phase
            while (startX <= half + stepX) {
                canvas.drawText(text, startX, baseline, halo)
                canvas.drawText(text, startX, baseline, fill)
                startX += stepX
            }
            baseline += stepY
            row++
        }
        canvas.restore()
    }

    private fun drawBand(canvas: Canvas, w: Float, h: Float, params: WatermarkParams) {
        val text = buildString {
            append(params.labelFor).append(": ").append(params.recipient.trim())
            append("  \u2022  ").append(params.labelPurpose).append(": ").append(params.purpose.trim())
            append("  \u2022  ").append(params.labelDate).append(": ").append(params.date)
        }
        val typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.WHITE
        }
        var size = w / 38f
        val minSize = max(w / 130f, 7f)
        val maxWidth = w - 2f * (w / 30f)
        paint.textSize = size
        while (paint.measureText(text) > maxWidth && size > minSize) {
            size *= 0.92f
            paint.textSize = size
        }
        val bandHeight = size * 2.3f
        if (bandHeight > h * 0.5f) return // never cover most of the image
        canvas.drawRect(0f, h - bandHeight, w, h, Paint().apply { color = Color.argb(216, 14, 38, 74) })
        val baseline = h - bandHeight / 2f + size * 0.36f
        canvas.drawText(text, w / 2f - paint.measureText(text) / 2f, baseline, paint)
    }
}
