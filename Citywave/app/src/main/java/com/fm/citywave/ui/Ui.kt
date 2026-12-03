package com.fm.citywave.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.fm.citywave.R
import kotlin.math.roundToInt

/**
 * 配色：深蓝黑底 + 半透明玻璃面 + 珊瑚橙主色。
 * panel / panel2 是历史名字，含义已经变成「玻璃面」，老页面不用改也能跟着变样。
 */
object C {
    /** 背景渐变的三段色。 */
    val bgTop = 0xFF0A1730.toInt()
    val bgMid = 0xFF060D1C.toInt()
    val bgBottom = 0xFF03060E.toInt()
    val bg = bgBottom

    /** 玻璃面：白色低透明度叠在背景上，看起来就是毛玻璃。 */
    val glass = 0x14FFFFFF
    val glassStrong = 0x26FFFFFF
    val glassLine = 0x1FFFFFFF

    val panel = glass
    val panel2 = glassStrong
    val line = glassLine

    val text = 0xFFF4F7FF.toInt()
    val dim = 0xFF9DAFCB.toInt()

    val accent = 0xFFFF6947.toInt()
    val onAccent = 0xFFFFF6F3.toInt()
    val blue = 0xFF3E7BFA.toInt()
    val green = 0xFF35C08B.toInt()
}

object Ui {
    /** 1 单位 = 屏幕宽的 1%，也等于 12.8dp（density 已在 Activity 里校正）。 */
    fun u(ctx: Context, v: Float): Int =
        (v * 12.8f * ctx.resources.displayMetrics.density + 0.5f).roundToInt()

    fun px(ctx: Context, v: Float): Int =
        (v * ctx.resources.displayMetrics.density + 0.5f).roundToInt()

    private val faces = HashMap<Int, Typeface>()

    /**
     * 内置字体只抽了常用字，台名里的拉丁扩展、阿拉伯、泰文要交给系统字体兜底，
     * 否则会显示成方块。API 29+ 用 CustomFallbackBuilder 串起来。
     */
    fun face(ctx: Context, weight: Int): Typeface = faces.getOrPut(weight) {
        val id = when {
            weight >= 600 -> R.font.noto_sans_sc_bold
            weight >= 450 -> R.font.noto_sans_sc_medium
            else -> R.font.noto_sans_sc_regular
        }
        val embedded = ResourcesCompat.getFont(ctx, id)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val chained = runCatching {
                val font = android.graphics.fonts.Font.Builder(ctx.resources, id).build()
                val family = android.graphics.fonts.FontFamily.Builder(font).build()
                Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif").build()
            }.getOrNull()
            if (chained != null) return@getOrPut chained
        }
        embedded ?: Typeface.DEFAULT
    }

    fun text(
        ctx: Context, value: CharSequence, sizeU: Float,
        color: Int = C.text, weight: Int = 400, lines: Int = 1
    ): TextView = TextView(ctx).apply {
        text = value
        setTextColor(color)
        typeface = face(ctx, weight)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, u(ctx, sizeU).toFloat())
        includeFontPadding = false
        maxLines = lines
        ellipsize = if (lines == 1) android.text.TextUtils.TruncateAt.END else null
        gravity = Gravity.CENTER_VERTICAL
    }

    fun card(ctx: Context, color: Int = C.panel, radiusU: Float = 1.2f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = u(ctx, radiusU).toFloat()
        }

    /**
     * 玻璃面：上亮下暗的竖向渐变 + 一根高光描边。
     * tint / tintAlpha 用来给「随机听 / 我的收藏 / 探索国家」这类卡片上色。
     */
    fun glass(
        ctx: Context,
        radiusU: Float = 1.6f,
        topAlpha: Int = 0x1F,
        bottomAlpha: Int = 0x0D,
        tint: Int? = null,
        tintTop: Int = 0x26,
        tintBottom: Int = 0x12,
        border: Boolean = true,
        borderAlpha: Int = 0x24,
    ): GradientDrawable {
        val top = if (tint == null) Color.argb(topAlpha, 255, 255, 255)
        else withAlpha(tint, tintTop)
        val bottom = if (tint == null) Color.argb(bottomAlpha, 255, 255, 255)
        else withAlpha(tint, tintBottom)
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            cornerRadius = u(ctx, radiusU).toFloat()
            if (border) {
                setStroke(
                    u(ctx, 0.09f).coerceAtLeast(1),
                    if (tint == null) Color.argb(borderAlpha, 255, 255, 255)
                    else withAlpha(tint, borderAlpha.coerceAtLeast(0x55))
                )
            }
        }
    }

    /** 焦点态：换成更亮的同色玻璃面，并轻微放大。 */
    fun attachFocus(
        v: View,
        radiusU: Float,
        tint: Int? = null,
        scale: Float = 1.02f,
        onFocused: (Boolean) -> Unit = {},
    ) {
        val ctx = v.context
        val normal = glass(ctx, radiusU, tint = tint)
        val focused = glass(
            ctx, radiusU,
            topAlpha = 0x38, bottomAlpha = 0x18, tint = tint,
            tintTop = 0x4A, tintBottom = 0x24, borderAlpha = 0x66,
        )
        v.isFocusable = true
        v.isFocusableInTouchMode = true
        v.background = normal
        v.setOnFocusChangeListener { view, has ->
            view.background = if (has) focused else normal
            view.animate().scaleX(if (has) scale else 1f).scaleY(if (has) scale else 1f)
                .setDuration(120L).start()
            view.elevation = if (has) u(ctx, 0.8f).toFloat() else 0f
            onFocused(has)
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun chip(ctx: Context, label: String, on: Boolean = false): TextView {
        val fg = if (on) C.onAccent else C.dim
        return text(ctx, label, 1.4f, fg, 500).apply {
            background = if (on) {
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
                    C.accent, 0xFFE8482B.toInt()
                )).apply { cornerRadius = u(ctx, 99f).toFloat() }
            } else {
                glass(ctx, 99f, topAlpha = 0x1A, bottomAlpha = 0x0F)
            }
            gravity = Gravity.CENTER
            val hp = u(ctx, 1.2f)
            setPadding(hp, 0, hp, 0)
            minHeight = u(ctx, 3.1f)
            isSingleLine = true
        }
    }

    fun circle(ctx: Context, color: Int, sizeU: Float): View = View(ctx).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        layoutParams = LinearLayout.LayoutParams(u(ctx, sizeU), u(ctx, sizeU))
    }

    fun spacer(ctx: Context, w: Float = 0f, h: Float = 0f): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(u(ctx, w), u(ctx, h))
    }

    fun weight(v: View, w: Float = 1f): View {
        val lp = v.layoutParams ?: LinearLayout.LayoutParams(0, 0)
        (lp as? LinearLayout.LayoutParams)?.weight = w
        if (lp.width == 0 && lp.height == 0) lp.height = LinearLayout.LayoutParams.MATCH_PARENT
        v.layoutParams = lp
        return v
    }

    fun focusable(v: View) {
        v.isFocusable = true
        v.isFocusableInTouchMode = true
    }

    fun dim(color: Int, alpha: Float): Int = Color.argb(
        (alpha * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color)
    )

    /** 2400 → 2.4K，980 → 980。 */
    fun count(n: Int): String = when {
        n >= 100_000 -> String.format("%.0fK", n / 1000f)
        n >= 10_000 -> String.format("%.1fK", n / 1000f)
        n >= 1_000 -> String.format("%.1fK", n / 1000f)
        else -> n.toString()
    }

    /** 珊瑚橙的圆形柔光，垫在「播放」按钮下面。 */
    class Glow(context: Context, private val color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val r = maxOf(w, h) / 2f
            paint.shader = RadialGradient(
                w / 2f, h / 2f, r,
                intArrayOf(withAlpha(color, 0x8A), withAlpha(color, 0x2E), withAlpha(color, 0x00)),
                floatArrayOf(0.30f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            if (width == 0) return
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            val d = minOf(width, height) * 0.5f
            canvas.drawCircle(rect.centerX(), rect.centerY(), d, paint)
        }
    }

    /** 圆角裁切的国旗（直接贴 bitmap 会带方角，和卡片不搭）。 */
    class FlagBox(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val dst = RectF()
        private val src = android.graphics.Rect()
        private var bmp: android.graphics.Bitmap? = null
        private val radius = u(context, 0.42f).toFloat()

        fun set(cc: String) {
            bmp = Flags.bitmap(context, cc)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val b = bmp
            path.reset()
            path.addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(path)
            if (b == null) {
                maskPaint.color = 0x22FFFFFF
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
            } else {
                // 按容器比例居中裁剪，避免国旗被拉扁
                val scale = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
                val dw = b.width * scale
                val dh = b.height * scale
                val left = (width - dw) / 2f
                val top = (height - dh) / 2f
                src.set(0, 0, b.width, b.height)
                dst.set(left, top, left + dw, top + dh)
                canvas.drawBitmap(b, src, dst, paint)
            }
            canvas.restore()
        }
    }
}
