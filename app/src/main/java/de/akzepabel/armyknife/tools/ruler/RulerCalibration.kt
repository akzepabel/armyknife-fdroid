package de.akzepabel.armyknife.tools.ruler

import android.content.Context
import android.util.DisplayMetrics
import androidx.core.content.edit

/** ISO/IEC 7810 ID-1: every bank card and most ID cards. */
const val CARD_WIDTH_MM = 85.60f
const val CARD_HEIGHT_MM = 53.98f
const val CARD_CORNER_MM = 3.18f

const val MIN_SCALE = 0.85f
const val MAX_SCALE = 1.15f

/**
 * Converts millimetres to pixels. Phones report their density (dpi) only approximately, so a
 * user-calibrated [scale] corrects it: 1.0 trusts the reported value.
 */
data class RulerScale(val dpi: Float, val scale: Float = 1f) {
    val pxPerMm: Float get() = dpi / 25.4f * scale
    val pxPerInch: Float get() = dpi * scale

    fun mm(px: Float) = px / pxPerMm
    fun px(mm: Float) = mm * pxPerMm

    companion object {
        /** xdpi and ydpi can differ slightly; the mean works in either orientation. */
        fun from(metrics: DisplayMetrics, scale: Float) = RulerScale((metrics.xdpi + metrics.ydpi) / 2f, scale)
    }
}

/** Clamps and rounds a calibration to 0.5% steps. */
fun normalizeScale(scale: Float): Float = (Math.round(scale * 200f) / 200f).coerceIn(MIN_SCALE, MAX_SCALE)

object RulerPrefs {
    fun scale(context: Context) = context.getSharedPreferences("ruler", Context.MODE_PRIVATE).getFloat("scale", 1f)

    fun setScale(context: Context, scale: Float) =
        context.getSharedPreferences("ruler", Context.MODE_PRIVATE).edit { putFloat("scale", normalizeScale(scale)) }
}
