package br.com.myhomear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Planta vetorial esquemática baseada na imagem fornecida.
 * A escala é calibrada pelo usuário usando uma parede de comprimento conhecido.
 */
class HouseMapView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val prefs = context.getSharedPreferences("myhome_ar", Context.MODE_PRIVATE)
    private var xMeters = 0f
    private var forwardMeters = 0f
    private var heading = 0f
    private var tracking = false
    private var pixelsPerMeter = prefs.getFloat("pixels_per_meter", 55f)
    private var calibrationCallback: ((Float) -> Unit)? = null
    private var firstCalibrationPoint: PointF? = null
    private var secondCalibrationPoint: PointF? = null

    fun updatePosition(x: Float, forward: Float, angle: Float, isTracking: Boolean) {
        xMeters = x
        forwardMeters = forward
        heading = angle
        tracking = isTracking
        invalidate()
    }

    fun beginScaleCalibration(onDistanceSelected: (Float) -> Unit) {
        calibrationCallback = onDistanceSelected
        firstCalibrationPoint = null
        secondCalibrationPoint = null
        invalidate()
    }

    fun cancelScaleCalibration() {
        calibrationCallback = null
        firstCalibrationPoint = null
        secondCalibrationPoint = null
        invalidate()
    }

    fun setPixelsPerMeter(value: Float) {
        if (value.isFinite() && value in 5f..1000f) {
            pixelsPerMeter = value
            prefs.edit().putFloat("pixels_per_meter", value).apply()
            invalidate()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP || calibrationCallback == null) return false
        val w = width.toFloat()
        val h = height.toFloat()
        val scale = min((w - 16f) / 637f, (h - 16f) / 470f)
        val offsetX = (w - 637f * scale) / 2f
        val offsetY = (h - 470f * scale) / 2f
        val px = ((event.x - offsetX) / scale).coerceIn(0f, 637f)
        val py = ((event.y - offsetY) / scale).coerceIn(0f, 470f)
        val point = PointF(px, py)
        if (firstCalibrationPoint == null) {
            firstCalibrationPoint = point
        } else {
            secondCalibrationPoint = point
            val a = firstCalibrationPoint!!
            val b = secondCalibrationPoint!!
            val distance = sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
            val callback = calibrationCallback
            calibrationCallback = null
            if (distance > 8f) callback?.invoke(distance)
            else {
                firstCalibrationPoint = null
                secondCalibrationPoint = null
            }
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = 0xE817242D.toInt()
        canvas.drawRoundRect(0f, 0f, w, h, 16f, 16f, paint)

        val mapScale = min((w - 16f) / 637f, (h - 16f) / 470f)
        val drawW = 637f * mapScale
        val drawH = 470f * mapScale
        val offsetX = (w - drawW) / 2f
        val offsetY = (h - drawH) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(mapScale, mapScale)

        paint.style = Paint.Style.FILL
        paint.color = 0xFFF4F1E8.toInt()
        canvas.drawRect(0f, 0f, 637f, 470f, paint)

        // Soft room fills improve readability without changing the schematic geometry.
        paint.style = Paint.Style.FILL
        paint.color = 0xFFE5EDF2.toInt()
        canvas.drawRect(8f, 9f, 269f, 178f, paint) // Quarto 01
        paint.color = 0xFFE8F0E4.toInt()
        canvas.drawRect(282f, 10f, 426f, 178f, paint) // Cozinha/lavanderia
        paint.color = 0xFFF3E8D8.toInt()
        canvas.drawRect(12f, 291f, 237f, 462f, paint) // Quarto 2
        paint.color = 0xFFE9E5F4.toInt()
        canvas.drawRect(254f, 266f, 628f, 462f, paint) // Sala/circulação

        paint.color = 0xFF26323A.toInt()
        paint.strokeWidth = 8f
        paint.strokeCap = Paint.Cap.SQUARE
        paint.style = Paint.Style.STROKE
        canvas.drawLine(2f, 3f, 435f, 3f, paint)
        canvas.drawLine(2f, 3f, 2f, 470f, paint)
        canvas.drawLine(2f, 185f, 276f, 185f, paint)
        canvas.drawLine(275f, 3f, 275f, 185f, paint)
        canvas.drawLine(434f, 3f, 434f, 255f, paint)
        canvas.drawLine(434f, 255f, 637f, 255f, paint)
        canvas.drawLine(2f, 280f, 245f, 280f, paint)
        canvas.drawLine(245f, 280f, 245f, 470f, paint)

        paint.color = 0xFFFF8A36.toInt()
        paint.strokeWidth = 9f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(66f, 185f, 118f, 185f, paint)
        canvas.drawLine(66f, 280f, 115f, 280f, paint)

        paint.style = Paint.Style.FILL
        paint.color = 0xFF30383D.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 22f
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        paint.setShadowLayer(2f, 0f, 1f, 0x66FFFFFF)
        canvas.drawText("QUARTO 01", 138f, 98f, paint)
        canvas.drawText("COZINHA", 354f, 94f, paint)
        canvas.drawText("LAVANDERIA", 354f, 124f, paint)
        canvas.drawText("CORREDOR", 130f, 236f, paint)
        canvas.drawText("QUARTO 02", 124f, 390f, paint)
        canvas.drawText("SALA", 520f, 365f, paint)
        paint.clearShadowLayer()

        val startX = 565f
        val startY = 368f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.color = 0xFF4C58D8.toInt()
        canvas.drawCircle(startX, startY, 20f, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0x334C58D8
        canvas.drawCircle(startX, startY, 15f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = 0xFF4C58D8.toInt()
        canvas.drawCircle(startX, startY, 20f, paint)

        val currentX = (startX + xMeters * pixelsPerMeter).coerceIn(255f, 625f)
        val currentY = (startY - forwardMeters * pixelsPerMeter).coerceIn(12f, 458f)
        if (tracking) {
            paint.style = Paint.Style.FILL
            paint.color = 0x5520A878
            canvas.drawCircle(currentX, currentY, 18f, paint)
            paint.color = 0xFF087F62.toInt()
            canvas.drawCircle(currentX, currentY, 11f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(currentX, currentY, 4.5f, paint)
            val tipX = currentX + sin(heading) * 34f
            val tipY = currentY - cos(heading) * 34f
            paint.color = 0xFF087FC1.toInt()
            paint.strokeWidth = 5f
            canvas.drawLine(currentX, currentY, tipX, tipY, paint)
            val arrow = Path().apply {
                moveTo(tipX, tipY)
                lineTo(tipX - 9f * cos(heading), tipY - 9f * sin(heading))
                lineTo(tipX + 9f * cos(heading), tipY + 9f * sin(heading))
                close()
            }
            canvas.drawPath(arrow, paint)
        }

        firstCalibrationPoint?.let { point ->
            paint.color = 0xFFFFB020.toInt()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(point.x, point.y, 10f, paint)
        }
        secondCalibrationPoint?.let { point ->
            paint.color = 0xFF16A6D9.toInt()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(point.x, point.y, 10f, paint)
            firstCalibrationPoint?.let { first ->
                paint.color = 0xFF16A6D9.toInt()
                paint.strokeWidth = 4f
                canvas.drawLine(first.x, first.y, point.x, point.y, paint)
            }
        }
        canvas.restore()

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 11f
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        paint.color = 0xFFFFFFFF.toInt()
        val footer = when {
            calibrationCallback != null && firstCalibrationPoint == null -> "CALIBRAÇÃO: toque no início da parede"
            calibrationCallback != null -> "CALIBRAÇÃO: toque no fim da parede"
            else -> "ESCALA: %.1f px/m".format(pixelsPerMeter)
        }
        canvas.drawText(footer, 10f, h - 4f, paint)
    }
}
