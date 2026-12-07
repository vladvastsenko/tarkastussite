package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.ceil
import kotlin.math.min

internal enum class PdfPhotoQuality {
    ORDINARY, HIGH;

    companion object {
        const val PREFERENCE = "pdf_photo_quality"
        const val PRINT_DPI = 300.0

        fun read(value: String?): PdfPhotoQuality = if (value == HIGH.name) HIGH else ORDINARY
    }

    /** A PDF point is 1/72 inch. The image's drawn rectangle and the source never change. */
    fun rasterSize(width: Int, height: Int, slotWidthPt: Float, slotHeightPt: Float, preserveDetail: Boolean = false): Pair<Int, Int> {
        require(width > 0 && height > 0)
        if (this == HIGH || preserveDetail || !slotWidthPt.isFinite() || !slotHeightPt.isFinite() ||
            slotWidthPt <= 0f || slotHeightPt <= 0f) return width to height
        val factor = min(1.0, maxOf(
            slotWidthPt.toDouble() * PRINT_DPI / 72.0 / width,
            slotHeightPt.toDouble() * PRINT_DPI / 72.0 / height
        ))
        return ceil(width * factor).toInt().coerceIn(1, width) to
            ceil(height * factor).toInt().coerceIn(1, height)
    }

    /** Returns the actual bitmap recorded by PdfDocument; recycle only after finishPage. */
    fun draw(canvas: Canvas, source: Bitmap, destination: RectF, preserveDetail: Boolean = false): Bitmap {
        val (w, h) = rasterSize(source.width, source.height, destination.width(), destination.height(), preserveDetail)
        val drawing = if (w == source.width && h == source.height) source
            else Bitmap.createScaledBitmap(source, w, h, true)
        try {
            canvas.drawBitmap(drawing, null, destination, Paint(Paint.FILTER_BITMAP_FLAG))
            return drawing
        } catch (failure: Throwable) {
            if (drawing !== source) drawing.recycle()
            throw failure
        }
    }
}
