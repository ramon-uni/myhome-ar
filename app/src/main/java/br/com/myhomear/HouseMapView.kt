package br.com.myhomear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Recria em vetor a planta enviada pelo usuário (imagem 637 x 470).
 * A escala de deslocamento é provisória até existir uma medida de parede confirmada.
 */
class HouseMapView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var xMeters = 0f
    private var forwardMeters = 0f
    private var heading = 0f
    private var tracking = false

    fun updatePosition(x: Float, forward: Float, angle: Float, isTracking: Boolean) {
        xMeters = x
        forwardMeters = forward
        heading = angle
        tracking = isTracking
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = 0xE817242D.toInt()
        canvas.drawRoundRect(0f, 0f, w, h, 16f, 16f, paint)

        val scale = min((w - 16f) / 637f, (h - 16f) / 470f)
        val drawW = 637f * scale
        val drawH = 470f * scale
        val offsetX = (w - drawW) / 2f
        val offsetY = (h - drawH) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        // Fundo dos cômodos e paredes conforme a planta original.
        paint.style = Paint.Style.FILL
        paint.color = 0xFFF7F7F4.toInt()
        canvas.drawRect(0f, 0f, 637f, 470f, paint)

        paint.color = 0xFF252A2D.toInt()
        paint.strokeWidth = 5f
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

        // Portas em laranja, mantendo os vãos vistos na referência.
        paint.color = 0xFFFF8A36.toInt()
        paint.strokeWidth = 6f
        canvas.drawLine(66f, 185f, 118f, 185f, paint)
        canvas.drawLine(66f, 280f, 115f, 280f, paint)

        paint.style = Paint.Style.FILL
        paint.color = 0xFF30383D.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 20f
        canvas.drawText("quarto 01", 138f, 98f, paint)
        canvas.drawText("cozinha e", 354f, 94f, paint)
        canvas.drawText("lavanderia", 354f, 124f, paint)
        canvas.drawText("corredor", 130f, 236f, paint)
        canvas.drawText("quarto 2", 124f, 390f, paint)
        canvas.drawText("sala", 520f, 365f, paint)

        // Posição inicial original (círculo azul/roxo na sala).
        val startX = 565f
        val startY = 368f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = 0xFF4C58D8.toInt()
        canvas.drawCircle(startX, startY, 17f, paint)

        // O ARCore fornece metros relativos; esta conversão visual é provisória.
        // 55 px/m preserva uma movimentação visível sem afirmar escala arquitetônica.
        val currentX = (startX + xMeters * 55f).coerceIn(255f, 625f)
        val currentY = (startY - forwardMeters * 55f).coerceIn(12f, 458f)
        if (tracking) {
            paint.style = Paint.Style.FILL
            paint.color = 0xFF20A878.toInt()
            canvas.drawCircle(currentX, currentY, 9f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(currentX, currentY, 3.5f, paint)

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
        canvas.restore()

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 10f
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawText(if (tracking) "POSIÇÃO ATUAL" else "PONTO INICIAL • SALA", 10f, h - 4f, paint)
    }
}
