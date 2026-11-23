package com.fm.citywave.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 首页右侧的「全球电台信号地图」。
 *
 * 静态层（陆地光点阵 + 全球连线）在尺寸确定时烘焙进一张 ALPHA_8 位图，
 * 每帧只画 7 个装饰节点、当前电台的电波圈和一颗沿弧线滑行的微光点，
 * 所以电视上开这个动效几乎不额外吃 CPU。
 *
 * 坐标为设计稿（1920×1080）比例：等距圆柱投影，地图横向 790→1920 并向右裁切。
 */
class SignalMapView(context: Context) : View(context) {

    private companion object {
        const val MAP_X0 = 790f
        const val MAP_W = 1130f
        const val LAT_TOP = 84f
        const val LAT_BOT = -56f
        const val MAP_Y0 = 158f
        const val MAP_H = 436f

        /** 电波：半径 12→130，一轮 3.2s，三圈错峰 1.07s。 */
        const val RING_PERIOD = 3200L
        const val RING_STAGGER = 1070L
        const val RING_MIN = 12f
        const val RING_MAX = 130f

        /** 暂停后残余电波在 300ms 内淡出。 */
        const val RING_FADE = 300L

        /** 弧线上那颗微光点的周期。 */
        const val TRACER_PERIOD = 9000L

        /** 每帧间隔：30fps 足够，省电。 */
        const val FRAME_MS = 32L

        val LAND = 0xFF8FB2E4.toInt()
        val LINK_BLUE = 0xFF5079B5.toInt()
        val LINK_WARM = 0xFFFF9674.toInt()
        val NODE_BLUE = 0xFF6FAEFF.toInt()
        val NODE_CORE = 0xFF9FC6FF.toInt()
        val SIGNAL = 0xFFFF704F.toInt()
    }

    /** 装饰性全球节点：真实经纬度，只做氛围，不代表在线状态。 */
    private class Node(
        val name: String,
        val lat: Double,
        val lon: Double,
        val durMs: Long,
        val phaseMs: Long,
    )

    private val nodes = arrayOf(
        Node("纽约", 40.7, -74.0, 5600, 0),
        Node("伦敦", 51.5, -0.13, 6910, 5870),
        Node("圣保罗", -23.5, -46.6, 5620, 3740),
        Node("拉各斯", 6.5, 3.4, 6930, 1610),
        Node("孟买", 19.1, 72.9, 5640, 7480),
        Node("悉尼", -33.9, 151.2, 6950, 5350),
        Node("开普敦", -33.9, 18.4, 5660, 3220),
    )

    /** 国家经纬度（cc → [lat, lon]），决定当前电台的信号点位置。 */
    private val geo: Map<String, DoubleArray> by lazy { loadGeo() }

    private var dots: FloatArray? = null      // [lat, lon, alpha] × n
    private var dotCount = 0
    private var staticLayer: Bitmap? = null
    private var layerW = 0
    private var layerH = 0

    private val bluePaths = ArrayList<Path>()
    private val warmPaths = ArrayList<Path>()
    private var stationX = 0f
    private var stationY = 0f
    private var stationLat: Double? = null
    private var stationLon: Double? = null
    private var stationCc: String? = null

    private var tracerPath: Path? = null
    private var tracerMeasure: android.graphics.PathMeasure? = null

    private var playing = false
    private var stoppedAt = 0L
    private var startAt = 0L
    private var attached = false

    private val main = Handler(Looper.getMainLooper())
    private val dotPaint = Paint()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun scaleS() = width / 1920f

    /** 帧计数：只有需要动的时候才在跑。 */
    private val tick = object : Runnable {
        override fun run() {
            if (!isActive()) return
            invalidate()
            main.postDelayed(this, FRAME_MS)
        }
    }

    private fun isActive(): Boolean =
        playing || (stoppedAt > 0 && now() - stoppedAt < RING_FADE)

    private fun now() = android.os.SystemClock.uptimeMillis()

    // ------------------------------------------------------------ 对外接口

    /** 当前电台的国家；传 null 表示没有电台，信号点与暖色弧线一起收起。 */
    fun setStation(cc: String?) {
        if (cc == stationCc) return
        stationCc = cc
        val v = cc?.let { geo[it] }
        stationLat = v?.get(0)
        stationLon = v?.get(1)
        layoutPaths()
        invalidate()
    }

    fun setPlaying(on: Boolean) {
        if (on == playing) return
        playing = on
        if (on) {
            stoppedAt = 0L
            startAt = now()
            kick()
        } else {
            stoppedAt = now()
            kick()
        }
    }

    private fun kick() {
        if (!attached || !isShown) return
        main.removeCallbacks(tick)
        main.post(tick)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        kick()
    }

    override fun onDetachedFromWindow() {
        attached = false
        main.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) kick() else main.removeCallbacks(tick)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        buildStaticLayer(w, h)
        layoutPaths()
    }

    // ------------------------------------------------------------ 资产

    private fun loadGeo(): Map<String, DoubleArray> {
        val out = HashMap<String, DoubleArray>(256)
        runCatching {
            val text = context.assets.open("data/country_geo.json")
                .use { String(it.readBytes(), StandardCharsets.UTF_8) }
            val o = JSONObject(text)
            o.keys().forEach { cc ->
                val a = o.optJSONArray(cc) ?: return@forEach
                if (a.length() >= 2) out[cc] = doubleArrayOf(a.getDouble(0), a.getDouble(1))
            }
        }
        return out
    }

    private fun loadDots() {
        if (dots != null) return
        val raw = runCatching {
            val text = context.assets.open("data/map_dots.b64")
                .use { String(it.readBytes(), StandardCharsets.UTF_8) }
            Base64.decode(text.trim(), Base64.DEFAULT)
        }.getOrNull() ?: ByteArray(0)
        if (raw.size < 2) return
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val n = bb.short.toInt() and 0xFFFF
        val need = 2 + n * 4 + n
        if (raw.size < need) return
        val out = FloatArray(n * 3)
        for (i in 0 until n) {
            out[i * 3] = bb.short / 100f
            out[i * 3 + 1] = bb.short / 100f
        }
        for (i in 0 until n) {
            out[i * 3 + 2] = (bb.get().toInt() and 0xFF) / 255f
        }
        dots = out
        dotCount = n
    }

    // ------------------------------------------------------------ 静态层

    private fun buildStaticLayer(w: Int, h: Int) {
        loadDots()
        val src = dots ?: return
        // 用普通 ARGB 位图而不是 ALPHA_8 蒙版：ALPHA_8 靠 Paint 颜色上色，
        // 个别电视 GPU 上会渲染成黑块，直接烤好颜色最稳。
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 1920f
        val dotSize = 2.5f * s

        // 左侧让开标题与播放键，下半段向下淡出
        val fadeX0 = 730f * s
        val fadeX1 = 950f * s
        val fadeY0 = h * 0.55f
        val fadeY1 = h * 0.93f

        for (i in 0 until dotCount) {
            val x = w * ((MAP_X0 + (src[i * 3 + 1] + 180f) / 360f * MAP_W) / 1920f)
            val y = h * ((MAP_Y0 + (LAT_TOP - src[i * 3]) / (LAT_TOP - LAT_BOT) * MAP_H) / 1080f)
            var a = src[i * 3 + 2]
            if (x < fadeX1) a *= ((x - fadeX0) / (fadeX1 - fadeX0)).coerceIn(0f, 1f)
            if (y > fadeY0) a *= (1f - (y - fadeY0) / (fadeY1 - fadeY0)).coerceIn(0f, 1f)
            if (a <= 0.01f) continue
            dotPaint.color = LAND
            dotPaint.alpha = (a * 255f).toInt().coerceIn(0, 255)
            c.drawRect(x, y, x + dotSize, y + dotSize, dotPaint)
        }
        staticLayer = bmp
        layerW = w
        layerH = h
    }

    // ------------------------------------------------------------ 路径

    private fun mx(lon: Double) =
        width * ((MAP_X0 + ((lon + 180.0) / 360.0 * MAP_W).toFloat()) / 1920f)

    private fun my(lat: Double) =
        height * ((MAP_Y0 + ((LAT_TOP - lat) / (LAT_TOP - LAT_BOT) * MAP_H).toFloat()) / 1080f)

    private fun quad(x0: Float, y0: Float, x1: Float, y1: Float, lift: Float): Path {
        val cx = (x0 + x1) / 2f
        val cy = (y0 + y1) / 2f - lift * hypot(x1 - x0, y1 - y0)
        return Path().apply {
            moveTo(x0, y0)
            quadTo(cx, cy, x1, y1)
        }
    }

    private fun layoutPaths() {
        if (width == 0 || height == 0) return
        bluePaths.clear()
        warmPaths.clear()
        val p = HashMap<String, FloatArray>(nodes.size)
        nodes.forEach { p[it.name] = floatArrayOf(mx(it.lon), my(it.lat)) }

        fun link(a: String, b: String, lift: Float) {
            val u = p[a] ?: return
            val v = p[b] ?: return
            bluePaths.add(quad(u[0], u[1], v[0], v[1], lift))
        }
        link("纽约", "伦敦", 0.26f)
        link("圣保罗", "拉各斯", 0.24f)
        link("孟买", "开普敦", 0.24f)
        link("伦敦", "拉各斯", 0.20f)

        val lat = stationLat
        val lon = stationLon
        if (lat != null && lon != null) {
            stationX = mx(lon)
            stationY = my(lat)
            val london = p["伦敦"]!!
            val sydney = p["悉尼"]!!
            warmPaths.add(quad(stationX, stationY, london[0], london[1], 0.30f))
            warmPaths.add(quad(stationX, stationY, sydney[0], sydney[1], 0.42f))
            val path = quad(london[0], london[1], stationX, stationY, 0.30f)
            tracerPath = path
            tracerMeasure = android.graphics.PathMeasure(path, false)
        } else {
            tracerPath = null
            tracerMeasure = null
        }
        invalidate()
    }

    // ------------------------------------------------------------ 绘制

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        if (layerW != width || layerH != height) buildStaticLayer(width, height)
        val s = scaleS()

        staticLayer?.let {
            canvas.drawBitmap(it, 0f, 0f, null)
        }

        // 全球连线：静止不动
        linePaint.strokeWidth = 1.15f * s
        linePaint.color = LINK_BLUE
        linePaint.alpha = 0x30
        bluePaths.forEach { canvas.drawPath(it, linePaint) }
        linePaint.color = LINK_WARM
        linePaint.alpha = 0x4D
        warmPaths.forEach { canvas.drawPath(it, linePaint) }

        val t = if (playing) now() - startAt else 0L
        drawNodes(canvas, s, t)
        drawSignal(canvas, s)
        drawTracer(canvas, s)
    }

    private fun drawNodes(canvas: Canvas, s: Float, t: Long) {
        val glowR = 11f * s
        nodes.forEach { n ->
            val x = mx(n.lon)
            val y = my(n.lat)
            // 呼吸：没有播放时停在中间值，画面保持安静
            val ph = if (playing) {
                ((t + n.phaseMs) % n.durMs).toFloat() / n.durMs
            } else 0.5f
            val k = (1f - cos(2.0 * Math.PI * ph).toFloat()) / 2f
            val core = 0.18f + 0.34f * k
            val glow = 0.40f + 0.45f * k
            glowPaint.shader = RadialGradient(
                x, y, glowR,
                intArrayOf(
                    Ui.withAlpha(NODE_BLUE, (0x30 * glow).toInt()),
                    Ui.withAlpha(NODE_BLUE, 0x00),
                ),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(x, y, glowR, glowPaint)
            glowPaint.shader = null
            glowPaint.color = NODE_CORE
            glowPaint.alpha = (core * 255f).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, y, 2.3f * s, glowPaint)
        }
    }

    private fun drawSignal(canvas: Canvas, s: Float) {
        if (stationLat == null) return
        val x = stationX
        val y = stationY

        // 光晕：随播放状态轻微呼吸
        val breathe = if (playing) {
            0.65f + 0.35f * (1f - cos(now() / 3600.0 * 2 * Math.PI).toFloat()) / 2f
        } else 1f
        val haloR = 30f * s
        glowPaint.shader = RadialGradient(
            x, y, haloR,
            intArrayOf(Ui.withAlpha(SIGNAL, (0x80 * breathe).toInt()), Ui.withAlpha(SIGNAL, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, haloR, glowPaint)
        glowPaint.shader = null

        // 三圈电波：暂停后 300ms 内整体淡出
        val fade = if (playing) 1f else {
            if (stoppedAt == 0L) 0f
            else (1f - (now() - stoppedAt).toFloat() / RING_FADE).coerceIn(0f, 1f)
        }
        if (fade > 0f) {
            val t = if (playing) now() - startAt else (stoppedAt - startAt)
            linePaint.strokeWidth = 1.6f * s
            for (i in 0 until 3) {
                val p = (((t + i * RING_STAGGER) % RING_PERIOD + RING_PERIOD) % RING_PERIOD)
                    .toFloat() / RING_PERIOD
                val r = (RING_MIN + (RING_MAX - RING_MIN) * p) * s
                linePaint.color = SIGNAL
                linePaint.alpha = (0.35f * (1f - p) * fade * 255f).toInt().coerceIn(0, 255)
                canvas.drawCircle(x, y, r, linePaint)
            }
        }

        // 核心
        fillPaint.color = SIGNAL
        fillPaint.alpha = 255
        canvas.drawCircle(x, y, 5f * s, fillPaint)
        fillPaint.color = 0xFFFFF1EA.toInt()
        canvas.drawCircle(x, y, 2.2f * s, fillPaint)
    }

    private fun drawTracer(canvas: Canvas, s: Float) {
        val m = tracerMeasure ?: return
        if (!playing) return
        val p = ((now() - startAt) % TRACER_PERIOD).toFloat() / TRACER_PERIOD
        val pos = FloatArray(2)
        m.getPosTan(p * m.length, pos, null)
        val fade = sin(p * Math.PI).toFloat() * 0.55f
        glowPaint.shader = null
        glowPaint.color = LINK_WARM
        glowPaint.alpha = (fade * 255f).toInt().coerceIn(0, 255)
        canvas.drawCircle(pos[0], pos[1], 2f * s, glowPaint)
    }
}
