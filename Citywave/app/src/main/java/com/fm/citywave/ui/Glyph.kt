package com.fm.citywave.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** 手绘图标：避免为 18 个小图标各放一份 vector xml。 */
class Glyph(
    context: Context,
    var kind: Kind,
    var tint: Int = C.text,
    sizeU: Float = 2f
) : View(context) {

    enum class Kind {
        HOME, GLOBE, PIN, STAR, STAR_FILL, SLIDERS, GEAR,
        PLAY, PAUSE, PREV, NEXT, HEART, HEART_FILL, SHUFFLE,
        VOLUME, CHEVRON_DOWN, PLAY_CIRCLE, HISTORY, CHECK,
        SEARCH, CHEVRON_RIGHT, CLOSE, EQUALIZER
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val box = RectF()

    init {
        layoutParams = android.widget.LinearLayout.LayoutParams(
            Ui.u(context, sizeU), Ui.u(context, sizeU)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height) / 24f
        canvas.save()
        canvas.translate((width - 24 * s) / 2f, (height - 24 * s) / 2f)
        canvas.scale(s, s)
        paint.color = tint
        paint.strokeWidth = 1.9f
        fill.color = tint
        when (kind) {
            Kind.HOME -> {
                val p = Path().apply {
                    moveTo(3.5f, 11f); lineTo(12f, 3.5f); lineTo(20.5f, 11f)
                    moveTo(5.5f, 9.8f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.8f)
                    moveTo(9.7f, 20f); lineTo(9.7f, 14f); lineTo(14.3f, 14f); lineTo(14.3f, 20f)
                }
                canvas.drawPath(p, paint)
            }
            Kind.GLOBE -> {
                canvas.drawCircle(12f, 12f, 8.6f, paint)
                canvas.drawOval(RectF(8.2f, 3.4f, 15.8f, 20.6f), paint)
                canvas.drawLine(3.6f, 12f, 20.4f, 12f, paint)
                canvas.drawLine(4.8f, 7.4f, 19.2f, 7.4f, paint)
                canvas.drawLine(4.8f, 16.6f, 19.2f, 16.6f, paint)
            }
            Kind.PIN -> {
                val p = Path().apply {
                    moveTo(12f, 21f)
                    cubicTo(12f, 21f, 5f, 14.4f, 5f, 9.5f)
                    cubicTo(5f, 5.6f, 8.1f, 3f, 12f, 3f)
                    cubicTo(15.9f, 3f, 19f, 5.6f, 19f, 9.5f)
                    cubicTo(19f, 14.4f, 12f, 21f, 12f, 21f)
                    close()
                }
                canvas.drawPath(p, paint)
                canvas.drawCircle(12f, 9.4f, 2.6f, paint)
            }
            Kind.STAR, Kind.STAR_FILL -> {
                val p = starPath()
                if (kind == Kind.STAR_FILL) canvas.drawPath(p, fill) else canvas.drawPath(p, paint)
            }
            Kind.SLIDERS -> {
                listOf(6.5f, 12f, 17.5f).forEachIndexed { i, y ->
                    canvas.drawLine(3.5f, y, 20.5f, y, paint)
                    val x = listOf(9f, 16f, 7f)[i]
                    canvas.drawCircle(x, y, 2.1f, fill)
                }
            }
            Kind.GEAR -> {
                canvas.drawCircle(12f, 12f, 3.1f, paint)
                repeat(8) { i ->
                    val a = Math.toRadians(i * 45.0)
                    val x1 = 12 + cos(a).toFloat() * 6.2f
                    val y1 = 12 + sin(a).toFloat() * 6.2f
                    val x2 = 12 + cos(a).toFloat() * 8.7f
                    val y2 = 12 + sin(a).toFloat() * 8.7f
                    canvas.drawLine(x1, y1, x2, y2, paint)
                }
                canvas.drawCircle(12f, 12f, 6.2f, paint)
            }
            Kind.PLAY -> canvas.drawPath(
                Path().apply { moveTo(8f, 4.8f); lineTo(19f, 12f); lineTo(8f, 19.2f); close() }, fill
            )
            Kind.PAUSE -> {
                canvas.drawRoundRect(RectF(7.2f, 4.6f, 10.6f, 19.4f), 1f, 1f, fill)
                canvas.drawRoundRect(RectF(13.4f, 4.6f, 16.8f, 19.4f), 1f, 1f, fill)
            }
            Kind.PREV -> {
                canvas.drawRoundRect(RectF(5f, 5f, 7.2f, 19f), 0.8f, 0.8f, fill)
                canvas.drawPath(Path().apply { moveTo(19f, 5f); lineTo(19f, 19f); lineTo(8f, 12f); close() }, fill)
            }
            Kind.NEXT -> {
                canvas.drawPath(Path().apply { moveTo(5f, 5f); lineTo(5f, 19f); lineTo(16f, 12f); close() }, fill)
                canvas.drawRoundRect(RectF(16.8f, 5f, 19f, 19f), 0.8f, 0.8f, fill)
            }
            Kind.HEART, Kind.HEART_FILL -> {
                val p = Path().apply {
                    moveTo(12f, 20f)
                    cubicTo(3.5f, 14.5f, 3f, 8.6f, 6.4f, 5.9f)
                    cubicTo(9.1f, 3.7f, 11.2f, 5.2f, 12f, 7.1f)
                    cubicTo(12.8f, 5.2f, 14.9f, 3.7f, 17.6f, 5.9f)
                    cubicTo(21f, 8.6f, 20.5f, 14.5f, 12f, 20f)
                    close()
                }
                if (kind == Kind.HEART_FILL) canvas.drawPath(p, fill) else canvas.drawPath(p, paint)
            }
            Kind.SHUFFLE -> {
                canvas.drawLine(3.5f, 7f, 7.5f, 7f, paint)
                canvas.drawLine(3.5f, 17f, 7.5f, 17f, paint)
                canvas.drawPath(Path().apply {
                    moveTo(7f, 7f); cubicTo(12f, 7f, 12f, 17f, 17.5f, 17f)
                }, paint)
                canvas.drawPath(Path().apply {
                    moveTo(7f, 17f); cubicTo(11f, 17f, 12f, 7f, 17.5f, 7f)
                }, paint)
                canvas.drawPath(Path().apply {
                    moveTo(15f, 4.5f); lineTo(20f, 7f); lineTo(15f, 9.5f)
                }, paint)
                canvas.drawPath(Path().apply {
                    moveTo(15f, 14.5f); lineTo(20f, 17f); lineTo(15f, 19.5f)
                }, paint)
            }
            Kind.VOLUME -> {
                canvas.drawPath(Path().apply {
                    moveTo(4f, 9.5f); lineTo(8f, 9.5f); lineTo(12.5f, 5.5f)
                    lineTo(12.5f, 18.5f); lineTo(8f, 14.5f); lineTo(4f, 14.5f); close()
                }, fill)
                canvas.drawArc(RectF(10.5f, 7.5f, 17.5f, 16.5f), -55f, 110f, false, paint)
                canvas.drawArc(RectF(9.5f, 4.5f, 21f, 19.5f), -55f, 110f, false, paint)
            }
            Kind.CHEVRON_DOWN -> canvas.drawPath(Path().apply {
                moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
            }, paint)
            Kind.PLAY_CIRCLE -> {
                canvas.drawCircle(12f, 12f, 8.8f, paint)
                canvas.drawPath(Path().apply {
                    moveTo(10f, 8f); lineTo(16f, 12f); lineTo(10f, 16f); close()
                }, fill)
            }
            Kind.HISTORY -> {
                canvas.drawArc(RectF(4f, 4f, 20f, 20f), -60f, 300f, false, paint)
                canvas.drawPath(Path().apply {
                    moveTo(4.6f, 4.2f); lineTo(4.2f, 8.6f); lineTo(8.4f, 7.6f)
                }, paint)
                canvas.drawLine(12f, 8f, 12f, 12.4f, paint)
                canvas.drawLine(12f, 12.4f, 15f, 14.2f, paint)
            }
            Kind.CHECK -> canvas.drawPath(Path().apply {
                moveTo(5f, 12.5f); lineTo(10f, 17.2f); lineTo(19f, 6.8f)
            }, paint)
            Kind.SEARCH -> {
                canvas.drawCircle(10.6f, 10.6f, 6.1f, paint)
                canvas.drawLine(15.2f, 15.2f, 20f, 20f, paint)
            }
            Kind.CHEVRON_RIGHT -> canvas.drawPath(Path().apply {
                moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
            }, paint)
            Kind.CLOSE -> {
                canvas.drawLine(6.5f, 6.5f, 17.5f, 17.5f, paint)
                canvas.drawLine(17.5f, 6.5f, 6.5f, 17.5f, paint)
            }
            Kind.EQUALIZER -> {
                canvas.drawLine(6f, 10f, 6f, 19f, paint)
                canvas.drawLine(12f, 5f, 12f, 19f, paint)
                canvas.drawLine(18f, 12f, 18f, 19f, paint)
            }
        }
        canvas.restore()
    }

    private fun starPath(): Path {
        val p = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians(-90.0 + i * 36.0)
            val r = if (i % 2 == 0) 9.2f else 3.9f
            val x = 12 + cos(angle).toFloat() * r
            val y = 12 + sin(angle).toFloat() * r
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }
}
