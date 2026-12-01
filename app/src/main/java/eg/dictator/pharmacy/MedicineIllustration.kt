package eg.dictator.pharmacy

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/** Dosage form used to pick the illustration shape. */
internal enum class MedicineForm { BOX, BOTTLE, TUBE, AMPOULE, DROPPER, SACHET }

internal fun detectMedicineForm(name: String): MedicineForm {
    val n = name.lowercase()
    fun has(vararg keys: String) = keys.any { n.contains(it) }
    return when {
        has("amp", "inj", "vial", "امبول", "أمبول", "حقن", "فيال") -> MedicineForm.AMPOULE
        has("drop", "eye", "nasal", "ear ", "نقط", "قطرة", "قطرات") -> MedicineForm.DROPPER
        has("syrup", "susp", "syr", "solution", "elixir", "lotion", "شراب", "معلق", "محلول", "غسول") -> MedicineForm.BOTTLE
        has("cream", "oint", "gel", "crm", "paste", "كريم", "مرهم", "جل", "معجون") -> MedicineForm.TUBE
        has("sachet", "powder", "granul", "فوار", "كيس", "اكياس", "أكياس", "بودرة") -> MedicineForm.SACHET
        else -> MedicineForm.BOX
    }
}

private val illustrationPalette = longArrayOf(
    0xFF1C5D97, 0xFF7A2E6B, 0xFF1F7A5A, 0xFFB5532A, 0xFF3D4F9E, 0xFF8A6D1B, 0xFF9C2F44, 0xFF2D7C8C
)

/**
 * Neutral generated illustration of a pack of the right shape and a stable colour for each name.
 * It is deliberately NOT a photograph of the real package, so it carries an "illustrative" caption
 * and is only shown when no real photo could be found.
 */
@Composable
internal fun MedicineIllustration(name: String?, modifier: Modifier = Modifier) {
    val label = name.orEmpty().substringBefore('|').trim()
    val form = detectMedicineForm(name.orEmpty())
    val colour = illustrationPalette[(label.lowercase().hashCode() and Int.MAX_VALUE) % illustrationPalette.size].toInt()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        drawIntoCanvas { canvas ->
            val c = canvas.nativeCanvas
            val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.FILL }
            val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F6F8.toInt(); style = Paint.Style.FILL }
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x33000000; style = Paint.Style.STROKE; strokeWidth = s * 0.012f
            }
            val cap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B3440.toInt(); style = Paint.Style.FILL }
            val r = s * 0.05f
            when (form) {
                MedicineForm.BOX -> {
                    val box = RectF(cx - s * 0.30f, cy - s * 0.36f, cx + s * 0.30f, cy + s * 0.36f)
                    c.drawRoundRect(box, r, r, body)
                    c.drawRoundRect(box, r, r, edge)
                    val band = RectF(box.left, cy - s * 0.10f, box.right, cy + s * 0.20f)
                    c.drawRect(band, light)
                    // Two pills on the front.
                    val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }
                    c.drawCircle(cx - s * 0.10f, cy + s * 0.05f, s * 0.055f, pill)
                    c.drawCircle(cx + s * 0.10f, cy + s * 0.05f, s * 0.055f, pill)
                }
                MedicineForm.BOTTLE -> {
                    val bottle = RectF(cx - s * 0.22f, cy - s * 0.18f, cx + s * 0.22f, cy + s * 0.38f)
                    c.drawRoundRect(bottle, r, r, body)
                    c.drawRoundRect(bottle, r, r, edge)
                    c.drawRect(RectF(cx - s * 0.10f, cy - s * 0.30f, cx + s * 0.10f, cy - s * 0.18f), body)
                    c.drawRoundRect(RectF(cx - s * 0.12f, cy - s * 0.38f, cx + s * 0.12f, cy - s * 0.30f), r / 2, r / 2, cap)
                    c.drawRect(RectF(bottle.left, cy - s * 0.02f, bottle.right, cy + s * 0.24f), light)
                }
                MedicineForm.TUBE -> {
                    val path = android.graphics.Path().apply {
                        moveTo(cx - s * 0.20f, cy - s * 0.36f)
                        lineTo(cx + s * 0.20f, cy - s * 0.36f)
                        lineTo(cx + s * 0.13f, cy + s * 0.22f)
                        lineTo(cx - s * 0.13f, cy + s * 0.22f)
                        close()
                    }
                    c.drawPath(path, body)
                    c.drawPath(path, edge)
                    c.drawRoundRect(RectF(cx - s * 0.12f, cy + s * 0.22f, cx + s * 0.12f, cy + s * 0.36f), r / 2, r / 2, cap)
                    c.drawRect(RectF(cx - s * 0.17f, cy - s * 0.14f, cx + s * 0.17f, cy + s * 0.08f), light)
                }
                MedicineForm.AMPOULE -> {
                    val amp = android.graphics.Path().apply {
                        moveTo(cx - s * 0.05f, cy - s * 0.36f)
                        lineTo(cx + s * 0.05f, cy - s * 0.36f)
                        lineTo(cx + s * 0.05f, cy - s * 0.18f)
                        cubicTo(cx + s * 0.20f, cy - s * 0.10f, cx + s * 0.18f, cy + s * 0.34f, cx, cy + s * 0.36f)
                        cubicTo(cx - s * 0.18f, cy + s * 0.34f, cx - s * 0.20f, cy - s * 0.10f, cx - s * 0.05f, cy - s * 0.18f)
                        close()
                    }
                    c.drawPath(amp, Paint(body).apply { alpha = 200 })
                    c.drawPath(amp, edge)
                    c.drawRect(RectF(cx - s * 0.14f, cy - s * 0.02f, cx + s * 0.14f, cy + s * 0.18f), light)
                }
                MedicineForm.DROPPER -> {
                    val bottle = RectF(cx - s * 0.16f, cy - s * 0.10f, cx + s * 0.16f, cy + s * 0.36f)
                    c.drawRoundRect(bottle, r, r, body)
                    c.drawRoundRect(bottle, r, r, edge)
                    c.drawRoundRect(RectF(cx - s * 0.09f, cy - s * 0.22f, cx + s * 0.09f, cy - s * 0.10f), r / 2, r / 2, cap)
                    c.drawRect(RectF(cx - s * 0.03f, cy - s * 0.36f, cx + s * 0.03f, cy - s * 0.22f), cap)
                    c.drawRect(RectF(bottle.left, cy + s * 0.05f, bottle.right, cy + s * 0.25f), light)
                }
                MedicineForm.SACHET -> {
                    val sachet = RectF(cx - s * 0.26f, cy - s * 0.30f, cx + s * 0.26f, cy + s * 0.30f)
                    c.drawRoundRect(sachet, r / 2, r / 2, body)
                    c.drawRoundRect(sachet, r / 2, r / 2, edge)
                    for (i in 0..5) {
                        c.drawRect(RectF(sachet.left, sachet.top + i * s * 0.006f, sachet.right, sachet.top + i * s * 0.006f + s * 0.003f), light)
                    }
                    c.drawRect(RectF(sachet.left, cy - s * 0.08f, sachet.right, cy + s * 0.14f), light)
                }
            }
            // Short product label on the light band.
            val text = label.take(14)
            if (text.isNotBlank() && s > 90f) {
                val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colour
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textSize = s * 0.075f
                }
                c.drawText(text, cx, cy + s * 0.09f, t)
            }
            if (s > 110f) {
                val cap2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF6B7885.toInt()
                    textAlign = Paint.Align.CENTER
                    textSize = s * 0.07f
                }
                c.drawText("صورة توضيحية", cx, h - s * 0.02f, cap2)
            }
        }
    }
}
