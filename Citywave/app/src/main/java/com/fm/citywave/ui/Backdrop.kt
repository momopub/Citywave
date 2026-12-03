package com.fm.citywave.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

/**
 * 全屏背景：深蓝黑渐变 + 两团柔光 + 一道很淡的弧线。
 * 一次画进 onDraw，不占额外图层，电视上跑起来便宜。
 */
class Backdrop(context: Context) : View(context) {

    private val base = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowBlue = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowWarm = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        // 用「宽描边 + 极低透明度」画弧，读起来是一道柔光带，而不是一根硬线。
        strokeWidth = Ui.u(context, 1.5f).toFloat()
        color = 0x0BFFFFFF
    }
    private val arc2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.u(context, 3.6f).toFloat()
        color = 0x06FFFFFF
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        base.shader = LinearGradient(
            0f, 0f, w * 0.35f, h.toFloat(),
            intArrayOf(C.bgTop, C.bgMid, C.bgBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        // 左上偏冷的光
        glowBlue.shader = RadialGradient(
            w * 0.62f, -h * 0.16f, h * 1.15f,
            intArrayOf(0x2E3E6BFF, 0x142246B8, 0x00000000),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        // 右下偏暖的光
        glowWarm.shader = RadialGradient(
            w * 0.86f, h * 0.78f, h * 0.95f,
            intArrayOf(0x2AFF6947, 0x10FF6947, 0x00000000),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), base)
        canvas.drawCircle(width * 0.62f, -height * 0.16f, height * 1.15f, glowBlue)
        canvas.drawCircle(width * 0.86f, height * 0.78f, height * 0.95f, glowWarm)

        // 右上角两道柔和的弧线，给深色背景一点层次（要能看见轮廓但不抢内容）
        val r = height * 1.02f
        canvas.drawCircle(width * 0.98f, height * 0.02f, r * 0.86f, arc)
        canvas.drawCircle(width * 0.98f, height * 0.02f, r, arc2)
    }
}
