package com.fm.citywave.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 首页风格的基础件：玻璃卡片、圆形图标按钮、快捷入口、国家卡片。
 * 所有可聚焦件都自带「焦点态」（更亮的玻璃 + 轻微放大），不依赖全局焦点环。
 */
object W {

    /** 圆形玻璃按钮。filled=true 时用珊瑚橙实心（播放键那种）。 */
    fun iconCircle(
        ctx: Context,
        kind: Glyph.Kind,
        diameterU: Float,
        glyphU: Float,
        onClick: () -> Unit,
        tint: Int? = null,
        glyphTint: Int = C.text,
        filled: Boolean = false,
    ): FrameLayout {
        val box = FrameLayout(ctx)
        val glyph = Glyph(ctx, kind, glyphTint, glyphU).apply {
            layoutParams = FrameLayout.LayoutParams(Ui.u(ctx, glyphU), Ui.u(ctx, glyphU)).apply {
                gravity = Gravity.CENTER
            }
        }
        box.addView(glyph)
        box.layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, diameterU), Ui.u(ctx, diameterU))
        if (filled) {
            val normal = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFFF7C5A.toInt(), 0xFFF0512F.toInt())
            ).apply { shape = GradientDrawable.OVAL }
            val hot = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFFF9375.toInt(), 0xFFFF5A34.toInt())
            ).apply { shape = GradientDrawable.OVAL }
            box.background = normal
            Ui.focusable(box)
            box.setOnClickListener { onClick() }
            box.setOnFocusChangeListener { v, has ->
                v.background = if (has) hot else normal
                v.animate().scaleX(if (has) 1.07f else 1f).scaleY(if (has) 1.07f else 1f)
                    .setDuration(120L).start()
            }
        } else {
            Ui.attachFocus(box, 99f, tint = tint, scale = 1.07f)
            box.setOnClickListener { onClick() }
        }
        box.tag = "circle"
        return box
    }

    /** 圆形按钮 + 下方文字标签（收藏 / 播放 / 下一个）。 */
    fun circleAction(
        ctx: Context,
        kind: Glyph.Kind,
        label: CharSequence,
        diameterU: Float,
        glyphU: Float,
        onClick: () -> Unit,
        tint: Int? = null,
        glyphTint: Int = C.text,
        filled: Boolean = false,
        glow: Boolean = false,
        labelColor: Int = C.dim,
        labelU: Float = 1.3f,
        /**
         * 按钮所在的方形槽。同一行的几个按钮都传一样的槽宽，
         * 圆心和下方文字才会落在同一条水平线上（只按直径排会差半个直径）。
         */
        slotU: Float = diameterU,
        labelGapU: Float = 0.5f,
    ): LinearLayout {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
        }
        val slot = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, slotU), Ui.u(ctx, slotU))
            clipChildren = false
        }
        if (glow) {
            // 光晕别超过槽（超过会被父容器裁掉，或者糊到上方的文字上）。
            val glowSize = maxOf(slotU, diameterU * 1.35f)
            slot.addView(Ui.Glow(ctx, C.accent), FrameLayout.LayoutParams(
                Ui.u(ctx, glowSize), Ui.u(ctx, glowSize)
            ).apply { gravity = Gravity.CENTER })
        }
        slot.addView(iconCircle(ctx, kind, diameterU, glyphU, onClick, tint, glyphTint, filled)
            .apply {
                layoutParams = FrameLayout.LayoutParams(
                    Ui.u(ctx, diameterU), Ui.u(ctx, diameterU)
                ).apply { gravity = Gravity.CENTER }
            })
        col.addView(slot)
        col.addView(Ui.text(ctx, label, labelU, labelColor, 500).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.u(ctx, labelGapU), 0, 0)
        })
        return col
    }

    /** 首页三个快捷入口。 */
    fun quickCard(
        ctx: Context,
        kind: Glyph.Kind,
        tint: Int,
        title: String,
        subtitle: String,
        onClick: () -> Unit,
    ): LinearLayout {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 1.15f), 0, Ui.u(ctx, 1.15f), 0)
        }
        val tileSize = 4.5f
        val tile = FrameLayout(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Ui.withAlpha(tint, 0xF0), Ui.withAlpha(tint, 0xB0))
            ).apply { cornerRadius = Ui.u(ctx, 1.15f).toFloat() }
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, tileSize), Ui.u(ctx, tileSize))
        }
        tile.addView(Glyph(ctx, kind, 0xFFFFFFFF.toInt(), 2.25f).apply {
            layoutParams = FrameLayout.LayoutParams(Ui.u(ctx, 2.25f), Ui.u(ctx, 2.25f)).apply {
                gravity = Gravity.CENTER
            }
        })
        card.addView(tile)

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(ctx, 1.1f) }
        }
        texts.addView(Ui.text(ctx, title, 1.95f, C.text, 600))
        texts.addView(Ui.text(ctx, subtitle, 1.32f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.28f), 0, 0)
        })
        card.addView(texts)
        card.addView(Glyph(ctx, Glyph.Kind.CHEVRON_RIGHT, Ui.dim(C.dim, 0.7f), 1.6f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.6f), Ui.u(ctx, 1.6f))
        })
        Ui.attachFocus(card, 1.6f, tint = tint, scale = 1.015f)
        card.setOnClickListener { onClick() }
        card.tag = "card"
        return card
    }

    /** 热门国家 / 国家网格用的小卡片：国旗 + 名称 + 数量 + 右箭头。 */
    fun countryTile(
        ctx: Context,
        cc: String,
        name: String,
        count: Int,
        suffix: String = "个电台",
        onClick: () -> Unit,
        onFocus: (() -> Unit)? = null,
    ): LinearLayout {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 0.95f), 0, Ui.u(ctx, 0.9f), 0)
        }
        val flag = Ui.FlagBox(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 2.35f), Ui.u(ctx, 1.62f))
        }
        flag.set(cc)
        card.addView(flag)

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(ctx, 0.85f) }
        }
        texts.addView(Ui.text(ctx, name, 1.5f, C.text, 500))
        texts.addView(Ui.text(ctx, "${Ui.count(count)} $suffix", 1.24f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.2f), 0, 0)
        })
        card.addView(texts)
        card.addView(Glyph(ctx, Glyph.Kind.CHEVRON_RIGHT, Ui.dim(C.dim, 0.6f), 1.4f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.4f), Ui.u(ctx, 1.4f))
        })
        Ui.attachFocus(card, 1.5f, scale = 1.02f) { if (it) onFocus?.invoke() }
        card.setOnClickListener { onClick() }
        card.tag = "card"
        return card
    }

    /** 首页「最近收听」用的小卡片：国旗 + 台名 + 国家·城市。 */
    fun recentTile(
        ctx: Context,
        cc: String,
        title: String,
        subtitle: String,
        onClick: () -> Unit,
    ): LinearLayout {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 0.95f), 0, Ui.u(ctx, 0.9f), 0)
        }
        val flag = Ui.FlagBox(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 2.35f), Ui.u(ctx, 1.62f))
        }
        flag.set(cc)
        card.addView(flag)

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(ctx, 0.85f) }
        }
        texts.addView(Ui.text(ctx, title, 1.5f, C.text, 500))
        if (subtitle.isNotEmpty()) {
            texts.addView(Ui.text(ctx, subtitle, 1.24f, C.dim, 400).apply {
                setPadding(0, Ui.u(ctx, 0.2f), 0, 0)
            })
        }
        card.addView(texts)
        Ui.attachFocus(card, 1.5f, scale = 1.02f)
        card.setOnClickListener { onClick() }
        card.tag = "card"
        return card
    }

    /** 子页面标题：大标题 + 副标题，右侧留一个插槽放操作。 */
    fun pageHeader(ctx: Context, title: String, subtitle: String): Pair<LinearLayout, LinearLayout> {
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val left = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(Ui.text(ctx, title, 2.7f, C.text, 700))
        left.addView(Ui.text(ctx, subtitle, 1.36f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.35f), 0, 0)
        })
        val right = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.BOTTOM
        }
        head.addView(left)
        head.addView(right)
        return head to right
    }

    /** 玻璃面板（弹层、设置分组）。 */
    fun glassBox(ctx: Context, radiusU: Float = 1.6f, paddingU: Float = 1.6f): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, radiusU)
            setPadding(
                Ui.u(ctx, paddingU), Ui.u(ctx, paddingU),
                Ui.u(ctx, paddingU), Ui.u(ctx, paddingU)
            )
        }

    fun spacer(ctx: Context, h: Float): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, Ui.u(ctx, h))
    }

    fun smallPill(ctx: Context, label: CharSequence, onClick: () -> Unit): TextView =
        Ui.text(ctx, label, 1.32f, C.text, 500).apply {
            background = Ui.glass(ctx, 99f)
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 1.1f), 0, Ui.u(ctx, 1.1f), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 3.0f)
            )
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { onClick() }
            val normal = background
            val hot = Ui.glass(ctx, 99f, topAlpha = 0x3A, bottomAlpha = 0x20, borderAlpha = 0x55)
            setOnFocusChangeListener { v, has ->
                v.background = if (has) hot else normal
                (v as TextView).setTextColor(if (has) C.text else C.dim)
            }
        }
}
