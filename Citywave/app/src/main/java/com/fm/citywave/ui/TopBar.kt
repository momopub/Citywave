package com.fm.citywave.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 顶栏：Logo（子页面时前面多一个返回）、搜索、设置、时钟。 */
class TopBar(
    context: Context,
    private val onHome: () -> Unit,
    private val onSearch: () -> Unit,
    private val onSettings: () -> Unit,
    private val onBack: () -> Unit,
) : LinearLayout(context) {

    private val backSlot: LinearLayout
    private val section: TextView
    private val time: TextView
    private val date: TextView
    private val backButton: android.view.View

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        backSlot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        addView(backSlot)

        // 复用「右箭头」图标翻 180° 当返回键；只建一次，切页时只切可见性
        backButton = W.iconCircle(context, Glyph.Kind.CHEVRON_RIGHT, 3.5f, 1.7f, { onBack() })
            .apply {
                rotation = 180f
                layoutParams = LayoutParams(Ui.u(context, 3.5f), Ui.u(context, 3.5f))
                    .apply { rightMargin = Ui.u(context, 0.9f) }
            }
        backSlot.addView(backButton)

        val logo = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { onHome() }
        }
        logo.addView(LogoMark(context), LayoutParams(Ui.u(context, 3.05f), Ui.u(context, 3.05f)))
        logo.addView(Ui.text(context, "Citywave", 2.05f, C.text, 700).apply {
            setPadding(Ui.u(context, 0.85f), 0, 0, 0)
        })
        addView(logo)

        section = Ui.text(context, "", 1.62f, C.dim, 500).apply {
            setPadding(Ui.u(context, 1.3f), Ui.u(context, 0.25f), 0, 0)
        }
        addView(section)

        addView(View(context), LayoutParams(0, 1, 1f))

        addView(W.iconCircle(context, Glyph.Kind.SEARCH, 4.15f, 1.85f, onSearch)
            .apply { layoutParams = LayoutParams(Ui.u(context, 4.15f), Ui.u(context, 4.15f)) })
        addView(W.iconCircle(context, Glyph.Kind.GEAR, 4.15f, 1.85f, onSettings)
            .apply {
                layoutParams = LayoutParams(Ui.u(context, 4.15f), Ui.u(context, 4.15f))
                    .apply { leftMargin = Ui.u(context, 0.75f) }
            })

        val clock = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.END
            setPadding(Ui.u(context, 1.5f), 0, 0, 0)
        }
        time = Ui.text(context, "", 2.0f, C.text, 600).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        date = Ui.text(context, "", 1.3f, C.dim, 400).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        clock.addView(time)
        clock.addView(date, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.u(context, 0.1f)
        })
        addView(clock)
        tickClock()
    }

    /** 子页面：显示返回键和当前栏目名；首页则隐藏。 */
    fun setSection(title: String?) {
        if (title == null) {
            section.text = ""
            section.visibility = View.GONE
            backSlot.visibility = View.GONE
            return
        }
        section.text = title
        section.visibility = View.VISIBLE
        backSlot.visibility = View.VISIBLE
    }

    fun tickClock() {
        val now = Date()
        time.text = SimpleDateFormat("HH:mm", Locale.CHINA).format(now)
        date.text = SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(now)
    }
}

/** Citywave 声波律动 Logo（五段垂直音柱，蓝绿渐变）。 */
class LogoMark(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        paint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF3E7BFA.toInt(), 0xFF35C08B.toInt(), 0xFFF4F7FF.toInt()),
            null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cy = h * 0.5f
        paint.strokeWidth = w * 0.12f
        val heights = floatArrayOf(0.28f, 0.58f, 0.84f, 0.58f, 0.28f)
        val xs = floatArrayOf(0.16f, 0.33f, 0.50f, 0.67f, 0.84f)
        for (i in heights.indices) {
            val x = w * xs[i]
            val half = h * heights[i] * 0.5f
            canvas.drawLine(x, cy - half, x, cy + half, paint)
        }
    }
}
