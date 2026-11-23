package com.fm.citywave.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * 无操作后的屏保（方案「电波覆盖 + 星云背景」）。
 *
 * 画面元素：
 * - 橙色发射点在四个角轮换，圆环一路扩散到铺满整屏；
 * - 背景三团暖橙 / 冷蓝 / 淡紫的星云色斑各自以几十秒的周期缓慢漂移，外加一层极淡的星点缓缓流动；
 * - 时钟在中间偏上缓慢横向巡游，底部提示缓慢横扫并明暗呼吸。
 *
 * 所有元素每帧都在动，屏幕上不存在长时间静止的像素，用来压烧屏。
 * 整个画面 onDraw 自绘（TextView 拼版在电视上会被量成一屏一个字符，全截成省略号）。
 *
 * 不走系统 Dream：这台 TCL 的 `screensaver_enabled` 是 0，
 * 调 `com.android.systemui.Somnambulator` 会立刻返回，屏幕上什么都不会发生。
 */
class ScreensaverView(context: Context) : View(context) {

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("M月d日 EEEE", Locale.CHINA)

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ACCENT
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF704F.toInt() }
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.face(context, 600)
        textAlign = Paint.Align.CENTER
        color = C.text
        letterSpacing = 0.02f
    }
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.face(context, 400)
        textAlign = Paint.Align.CENTER
        color = C.dim
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.face(context, 400)
        textAlign = Paint.Align.CENTER
        color = C.dim
    }

    private val shaderMatrix = Matrix()
    private var base: Bitmap? = null
    private var baseShader: LinearGradient? = null
    private val nebulaShaders = arrayOfNulls<RadialGradient>(3)
    private var glowShader: RadialGradient? = null

    /** 漂移的星点：40 颗，归一化坐标 + 各自速度，越界后从另一侧绕回来。 */
    private val starCount = 44
    private val stars = FloatArray(starCount * 3)
    private val starPoints = FloatArray(starCount * 2)
    private val random = Random(SystemClock.uptimeMillis())

    private var attached = false
    private var startAt = 0L
    private var lastClock = ""
    private var lastDate = ""

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        starPaint.color = 0xFFDCE6FF.toInt()
        for (i in 0 until starCount) {
            stars[i * 3] = random.nextFloat()
            stars[i * 3 + 1] = random.nextFloat()
            stars[i * 3 + 2] = 0.004f + random.nextFloat() * 0.010f
        }
    }

    /** 方案里不展示电台名，这里只留接口，方便以后加一行。 */
    fun bind(@Suppress("UNUSED_PARAMETER") title: String?) {
        refreshClock()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildBackdrop(w, h)
    }

    private fun buildBackdrop(w: Int, h: Int) {
        base?.recycle()
        base = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(base!!)
        baseShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xFF0A1424.toInt(), 0xFF050A15.toInt(), 0xFF010205.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        basePaint.shader = baseShader
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), basePaint)
        basePaint.shader = null

        val r = maxOf(w, h) * 0.62f
        nebulaShaders[0] = RadialGradient(
            0f, 0f, r, intArrayOf(0x33FF704F.toInt(), 0x00000000), null, Shader.TileMode.CLAMP
        )
        nebulaShaders[1] = RadialGradient(
            0f, 0f, r * 1.05f, intArrayOf(0x2A3E7BFA.toInt(), 0x00000000), null, Shader.TileMode.CLAMP
        )
        nebulaShaders[2] = RadialGradient(
            0f, 0f, r * 0.9f, intArrayOf(0x22A274E8.toInt(), 0x00000000), null, Shader.TileMode.CLAMP
        )
        glowShader = RadialGradient(
            0f, 0f, maxOf(w, h) * 0.075f,
            intArrayOf(0x66FF704F.toInt(), 0x22FF704F.toInt(), 0x00000000),
            floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        startAt = SystemClock.uptimeMillis()
        refreshClock()
        requestFocus()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    private fun refreshClock() {
        val now = Date()
        lastClock = timeFmt.format(now)
        lastDate = dateFmt.format(now)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val u = Ui.u(context, 1f).toFloat()
        val t = (SystemClock.uptimeMillis() - startAt) / 1000f

        val bmp = base
        if (bmp != null) canvas.drawBitmap(bmp, 0f, 0f, null)
        drawNebula(canvas, w, h, t)
        drawStars(canvas, w, h, t)

        // 时钟在中间偏上横向巡游，跟四角的发射点错开
        val clockX = w * (0.5f + 0.20f * sin(t * TAU / 28f))
        val clockY = h * (0.48f + 0.03f * cos(t * TAU / 28f))
        clockPaint.textSize = u * 8.4f
        datePaint.textSize = u * 1.8f
        val fm = clockPaint.fontMetrics
        val clockBaseline = clockY - fm.ascent
        canvas.drawText(lastClock, clockX, clockBaseline, clockPaint)
        // 日期接在时钟下面：按时钟这一行的真实底部算，别再跟数字叠在一起
        val dateTop = clockBaseline + fm.descent + u * 1.7f
        canvas.drawText(lastDate, clockX, dateTop - datePaint.fontMetrics.ascent, datePaint)

        drawEmit(canvas, w, h, u, t)
        drawHint(canvas, w, h, u, t)

        if (attached) postInvalidateDelayed(FRAME_MS)
    }

    /** 三团星云色斑，各自的周期不同，合起来每几十秒就把整屏走一遍。 */
    private fun drawNebula(canvas: Canvas, w: Float, h: Float, t: Float) {
        val cx = floatArrayOf(
            w * (0.5f + 0.42f * sin(t * TAU / 47f)),
            w * (0.5f - 0.40f * sin(t * TAU / 53f + 1.1f)),
            w * (0.5f + 0.36f * cos(t * TAU / 61f + 2.0f))
        )
        val cy = floatArrayOf(
            h * (0.5f + 0.40f * cos(t * TAU / 59f)),
            h * (0.5f + 0.38f * sin(t * TAU / 67f + 0.4f)),
            h * (0.5f - 0.36f * sin(t * TAU / 71f + 1.7f))
        )
        for (i in 0..2) {
            val shader = nebulaShaders[i] ?: continue
            shaderMatrix.setTranslate(cx[i], cy[i])
            shader.setLocalMatrix(shaderMatrix)
            nebulaPaint.shader = shader
            // 亮度也在缓慢呼吸，避免色斑固定在同一个明度上
            val breathe = 0.75f + 0.25f * sin(t * TAU / 23f + i)
            nebulaPaint.alpha = (255 * breathe).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, nebulaPaint)
        }
        nebulaPaint.shader = null
        nebulaPaint.alpha = 255
    }

    /** 极淡的星点缓慢斜向流动，走到边上从另一侧绕回来。 */
    private fun drawStars(canvas: Canvas, w: Float, h: Float, t: Float) {
        starPaint.alpha = 0x3C
        starPaint.strokeWidth = Ui.u(context, 0.09f).toFloat()
        for (i in 0 until starCount) {
            val speed = stars[i * 3 + 2]
            val x = ((stars[i * 3] + t * speed) % 1f + 1f) % 1f
            val y = ((stars[i * 3 + 1] + t * speed * 0.35f) % 1f + 1f) % 1f
            starPoints[i * 2] = x * w
            starPoints[i * 2 + 1] = y * h
        }
        canvas.drawPoints(starPoints, starPaint)
    }

    /** 发射点在四个角轮换（停 6 秒走 3 秒），圆环半径一路扩散到能盖住整屏。 */
    private fun drawEmit(canvas: Canvas, w: Float, h: Float, u: Float, t: Float) {
        val leg = EMIT_HOLD + EMIT_MOVE
        val slot = (t % (leg * 4f)) / leg
        val from = if (slot.toInt() >= 4) 0 else slot.toInt()
        val frac = (slot - from).coerceIn(0f, 1f)
        val move = ((frac - EMIT_HOLD / leg) / (EMIT_MOVE / leg)).coerceIn(0f, 1f)
        val eased = move * move * (3f - 2f * move)
        val next = (from + 1) % 4
        val x = lerp(POINTS[from * 2] * w, POINTS[next * 2] * w, eased)
        val y = lerp(POINTS[from * 2 + 1] * h, POINTS[next * 2 + 1] * h, eased)

        val maxR = 0.80f * hypot(w, h)
        ringPaint.strokeWidth = maxOf(1.6f, u * 0.16f)
        for (i in 0 until 3) {
            val p = ((t + i * (RING_PERIOD / 3f)) % RING_PERIOD) / RING_PERIOD
            val ease = 1f - (1f - p) * (1f - p)
            ringPaint.alpha = (255 * 0.42f * (1f - ease)).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, y, maxR * ease, ringPaint)
        }

        val glow = glowShader
        if (glow != null) {
            shaderMatrix.setTranslate(x, y)
            glow.setLocalMatrix(shaderMatrix)
            dotPaint.shader = glow
            dotPaint.alpha = 0x8C
            canvas.drawCircle(x, y, maxOf(w, h) * 0.075f, dotPaint)
            dotPaint.shader = null
            dotPaint.alpha = 255
        }
        canvas.drawCircle(x, y, maxOf(2.4f, u * 0.34f), dotPaint)
    }

    /** 底部提示：左右缓慢扫 + 明暗呼吸，不留固定高对比度的像素。 */
    private fun drawHint(canvas: Canvas, w: Float, h: Float, u: Float, t: Float) {
        hintPaint.textSize = u * 1.25f
        val x = w / 2f + w * 0.07f * sin(t * TAU / 14f)
        hintPaint.alpha = (255 * (0.55f + 0.20f * sin(t * TAU / 14f))).toInt().coerceIn(0, 255)
        canvas.drawText("按任意键返回", x, h - u * 5.2f, hintPaint)
        hintPaint.alpha = 255
    }

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    private companion object {
        const val TAU = 6.2831855f
        const val FRAME_MS = 33L
        const val RING_PERIOD = 7.2f
        const val EMIT_HOLD = 6f
        const val EMIT_MOVE = 3f
        const val ACCENT = 0xFFFF704F.toInt()
        /** 四个角的发射点位置（相对屏幕宽高）。 */
        val POINTS = floatArrayOf(0.22f, 0.26f, 0.78f, 0.26f, 0.78f, 0.74f, 0.22f, 0.74f)
    }
}
