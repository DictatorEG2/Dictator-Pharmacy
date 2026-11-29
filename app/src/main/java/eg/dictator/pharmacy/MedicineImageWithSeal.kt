package eg.dictator.pharmacy

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

/**
 * Displays a medicine pack with a small circular pharmacy ownership seal.
 * The source image is never modified; the seal is composited at render time.
 */
@Composable
internal fun MedicineImageWithSeal(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    Box(modifier) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale
        )
        Canvas(Modifier.fillMaxSize()) {
            val diameter = size.minDimension * 0.34f
            if (diameter < 24.dp.toPx()) return@Canvas
            val padding = size.minDimension * 0.035f
            val left = size.width - diameter - padding
            val top = size.height - diameter - padding
            val rect = RectF(left, top, left + diameter, top + diameter)
            val cx = rect.centerX()
            val cy = rect.centerY()
            val navy = android.graphics.Color.argb(190, 18, 43, 62)
            val crimson = android.graphics.Color.argb(190, 145, 28, 55)
            val gold = android.graphics.Color.argb(205, 205, 170, 105)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = diameter * 0.035f
                    color = navy
                }
                native.drawCircle(cx, cy, diameter * 0.47f, paint)
                paint.strokeWidth = diameter * 0.018f
                paint.color = gold
                native.drawCircle(cx, cy, diameter * 0.405f, paint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = navy
                    textSize = diameter * 0.105f
                    typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    style = Paint.Style.FILL
                }
                val topPath = Path().apply {
                    addArc(RectF(cx - diameter * 0.36f, cy - diameter * 0.36f, cx + diameter * 0.36f, cy + diameter * 0.36f), 205f, 130f)
                }
                native.drawTextOnPath("AHMED FOULY PHARMACY", topPath, 0f, 0f, textPaint)

                val bottomPaint = Paint(textPaint).apply { color = crimson; textSize = diameter * 0.095f }
                val bottomPath = Path().apply {
                    addArc(RectF(cx - diameter * 0.36f, cy - diameter * 0.36f, cx + diameter * 0.36f, cy + diameter * 0.36f), 48f, 84f)
                }
                native.drawTextOnPath("Dictator_EG", bottomPath, 0f, 0f, bottomPaint)

                val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = crimson
                    style = Paint.Style.FILL
                }
                val arm = diameter * 0.105f
                val thick = diameter * 0.065f
                native.drawRoundRect(cx - thick / 2f, cy - arm, cx + thick / 2f, cy + arm, thick / 5f, thick / 5f, crossPaint)
                native.drawRoundRect(cx - arm, cy - thick / 2f, cx + arm, cy + thick / 2f, thick / 5f, thick / 5f, crossPaint)
            }
        }
    }
}
