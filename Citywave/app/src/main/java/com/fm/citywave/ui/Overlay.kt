package com.fm.citywave.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * 窗内弹层。不用 Dialog：Dialog 是独立窗口，全局焦点环画不到上面，
 * 电视上会变成「看不见当前选中项」。
 */
class Overlay(private val host: FrameLayout, private val background: ViewGroup) {

    private var scrim: FrameLayout? = null
    private var returnFocus: View? = null
    var isShowing: Boolean = false
        private set

    val context: Context get() = host.context

    fun show(content: View, firstFocus: View?, onClose: (() -> Unit)? = null) {
        close()
        // 关掉弹层后焦点要回到打开它的那一项，否则会掉到 Dock 上。
        val back = host.findFocus()
        val ctx = host.context
        val frame = FrameLayout(ctx).apply {
            setBackgroundColor(0xCC050A14.toInt())
            isClickable = true
            setOnClickListener { }
        }
        frame.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })

        // 覆盖层插在焦点环下面，焦点环始终保持最上层。
        val index = (host.childCount - 1).coerceAtLeast(0)
        host.addView(frame, index, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        background.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        scrim = frame
        returnFocus = back
        isShowing = true
        closeCallback = onClose
        (firstFocus ?: frame).post { (firstFocus ?: frame).requestFocus() }
    }

    private var closeCallback: (() -> Unit)? = null

    fun close(): Boolean {
        val frame = scrim ?: return false
        host.removeView(frame)
        scrim = null
        isShowing = false
        background.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        val back = returnFocus
        returnFocus = null
        if (back != null && back.isAttachedToWindow && back.isShown) back.requestFocus()
        val cb = closeCallback
        closeCallback = null
        cb?.invoke()
        return true
    }
}

/** 二次确认面板（清空收藏 / 清空最近）。 */
fun Overlay.confirm(
    title: String,
    message: String,
    okLabel: String = "确认",
    onOk: () -> Unit,
) {
    val ctx: Context = context
    val panel = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.glass(ctx, 2.0f, topAlpha = 0x2A, bottomAlpha = 0x18, borderAlpha = 0x3A)
        setPadding(Ui.u(ctx, 2.0f), Ui.u(ctx, 1.6f), Ui.u(ctx, 2.0f), Ui.u(ctx, 1.6f))
    }
    panel.addView(Ui.text(ctx, title, 1.9f, C.text, 700))
    panel.addView(Ui.text(ctx, message, 1.4f, C.dim, 400, 3).apply {
        setPadding(0, Ui.u(ctx, 0.7f), 0, 0)
    })

    val row = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
        setPadding(0, Ui.u(ctx, 1.5f), 0, 0)
    }
    fun pill(label: String, accent: Boolean, onClick: () -> Unit): View =
        Ui.text(ctx, label, 1.4f, if (accent) C.onAccent else C.text, 500).apply {
            val normal = if (accent) {
                android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFFFF7C5A.toInt(), 0xFFF0512F.toInt())
                ).apply { cornerRadius = Ui.u(ctx, 99f).toFloat() }
            } else {
                Ui.glass(ctx, 99f, topAlpha = 0x1F, bottomAlpha = 0x12)
            }
            val hot = if (accent) {
                android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFFFF9375.toInt(), 0xFFFF5A34.toInt())
                ).apply { cornerRadius = Ui.u(ctx, 99f).toFloat() }
            } else {
                Ui.glass(ctx, 99f, topAlpha = 0x3C, bottomAlpha = 0x22, borderAlpha = 0x55)
            }
            background = normal
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 2.0f), Ui.u(ctx, 0.85f), Ui.u(ctx, 2.0f), Ui.u(ctx, 0.85f))
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { onClick() }
            setOnFocusChangeListener { v, has ->
                v.background = if (has) hot else normal
                v.animate().scaleX(if (has) 1.05f else 1f).scaleY(if (has) 1.05f else 1f)
                    .setDuration(120L).start()
            }
        }
    val cancel = pill("取消", false) { close() }
    val ok = pill(okLabel, true) {
        close()
        onOk()
    }
    row.addView(cancel)
    row.addView(ok, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { leftMargin = Ui.u(ctx, 0.9f) })
    panel.addView(row)
    show(panel, ok)
}
