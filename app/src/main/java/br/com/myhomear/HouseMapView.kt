package br.com.myhomear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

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
        canvas.drawRoundRect(0f, 0f, w, h, 18f, 18f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = 13f
        paint.isFakeBoldText = true
        canvas.drawText("MAPA ESQUEMÁTICO", 14f, 22f, paint)
        paint.isFakeBoldText = false
        paint.textSize = 9f
        paint.color = 0xFFB9C8D3.toInt()
        canvas.drawText("sem escala real", 14f, 36f, paint)

        val left = w * .09f
        val right = w * .91f
        val top = 48f
        val bottom = h - 18f
        val midX = w * .51f
        val bedroomBottom = top + (bottom - top) * .27f
        val hallBottom = top + (bottom - top) * .49f
        val livingBottom = top + (bottom - top) * .76f

        drawRoom(canvas, left, top, midX, bedroomBottom, "QUARTO 01")
        drawRoom(canvas, midX, top, right, bedroomBottom, "QUARTO 2")
        drawRoom(canvas, left, bedroomBottom, right, hallBottom, "CORREDOR")
        drawRoom(canvas, left, hallBottom, midX, livingBottom, "SALA")
        drawRoom(canvas, left, livingBottom, right, bottom, "COZINHA / LAV.")

        // Portas representadas por pequenos segmentos âmbar.
        paint.color = 0xFFFFB45C.toInt()
        paint.strokeWidth = 4f
        canvas.drawLine(midX - 18f, bedroomBottom, midX + 18f, bedroomBottom, paint)
        canvas.drawLine(left + 25f, hallBottom, left + 60f, hallBottom, paint)
        canvas.drawLine(midX - 18f, livingBottom, midX + 18f, livingBottom, paint)

        // A posição inicial é uma referência provisória dentro da sala.
        val px = (w * .30f + xMeters * (w * .105f)).coerceIn(left + 8f, right - 8f)
        val py = (top + (bottom - top) * .63f - forwardMeters * (h * .085f)).coerceIn(top + 8f, bottom - 8f)
        paint.color = if (tracking) 0xFF55E6A5.toInt() else 0xFFFFC46B.toInt()
        canvas.drawCircle(px, py, 8f, paint)
        paint.color = 0xFF10202A.toInt()
        canvas.drawCircle(px, py, 3f, paint)

        val arrowLength = 24f
        val tipX = px + sin(heading) * arrowLength
        val tipY = py - cos(heading) * arrowLength
        paint.color = 0xFF70C7FF.toInt()
        paint.strokeWidth = 3.5f
        canvas.drawLine(px, py, tipX, tipY, paint)
        val a = Path().apply {
            moveTo(tipX, tipY)
            lineTo(tipX - 7f * cos(heading), tipY - 7f * sin(heading))
            lineTo(tipX + 7f * cos(heading), tipY + 7f * sin(heading))
            close()
        }
        canvas.drawPath(a, paint)
        paint.textSize = 9f
        paint.color = 0xFFDAE5EC.toInt()
        canvas.drawText(if (tracking) "VOCÊ" else "AGUARDANDO", left, bottom + 13f, paint)
    }

    private fun drawRoom(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, label: String) {
        paint.color = 0xFF304653.toInt()
        canvas.drawRect(l, t, r, b, paint)
        paint.color = 0xFF9FB3BF.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRect(l, t, r, b, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFE5EDF2.toInt()
        paint.textSize = 10f
        paint.isFakeBoldText = true
        val tw = paint.measureText(label)
        canvas.drawText(label, (l + r - tw) / 2f, (t + b) / 2f + 4f, paint)
        paint.isFakeBoldText = false
    }
}
