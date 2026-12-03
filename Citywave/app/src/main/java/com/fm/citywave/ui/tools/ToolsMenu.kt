package com.fm.citywave.ui.tools

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.fm.citywave.model.Station
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui

/** 长按确定 / 菜单键弹出的工具面板（窗内覆盖层，焦点环可见）。 */
class ToolsMenu(private val shell: Shell) {

    val isShowing: Boolean get() = shell.overlay.isShowing

    fun show(station: Station?) {
        val ctx = shell.context
        val st = station ?: shell.player.current
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, 2.0f, topAlpha = 0x2A, bottomAlpha = 0x18, borderAlpha = 0x3A)
            setPadding(Ui.u(ctx, 1.8f), Ui.u(ctx, 1.3f), Ui.u(ctx, 1.8f), Ui.u(ctx, 1.6f))
        }

        panel.addView(Ui.text(ctx, st?.name ?: "没有正在播放的电台", 1.85f, C.text, 700))
        val city = if (st != null && st.cityZh.isNotEmpty()) " · ${st.cityZh}" else ""
        panel.addView(Ui.text(
            ctx,
            if (st == null) "先在列表里选一个台，或按随机听"
            else "${st.countryZh}$city · ${st.genreZh} · ${st.langZh} · ${st.bitrate}",
            1.35f, C.dim, 400
        ).apply { setPadding(0, Ui.u(ctx, 0.35f), 0, 0) })

        val rows = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.u(ctx, 1.2f), 0, 0)
        }
        var first: View? = null
        fun add(label: String, kind: Glyph.Kind, action: () -> Unit) {
            val row = toolRow(label, kind) {
                shell.overlay.close()
                action()
            }
            if (first == null) first = row
            rows.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 4.7f)
            ).apply { bottomMargin = Ui.u(ctx, 0.5f) })
        }

        if (st != null) {
            val fav = shell.store.isFavorite(st.id, st.url)
            add(if (fav) "取消收藏" else "收藏这个台", Glyph.Kind.STAR_FILL) {
                shell.store.toggleFavorite(shell.repo.toSaved(st))
                shell.toast(if (fav) "已取消收藏" else "已收藏「${st.name}」")
                shell.refreshChrome()
            }
            add("重新连接", Glyph.Kind.PLAY_CIRCLE) {
                shell.player.retry()
                shell.refreshChrome()
            }
            add("查看电台信息", Glyph.Kind.GLOBE) { showInfo(st) }
        }
        add("关闭", Glyph.Kind.CHEVRON_DOWN) { }
        panel.addView(rows)
        shell.overlay.show(panel, first)
    }

    fun dismiss() {
        shell.overlay.close()
    }

    private fun toolRow(label: String, kind: Glyph.Kind, onClick: () -> Unit): LinearLayout {
        val ctx = shell.context
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 1.2f), 0, Ui.u(ctx, 1.2f), 0)
            Ui.attachFocus(this, 1.25f, scale = 1.012f)
            setOnClickListener { onClick() }
        }
        row.addView(Glyph(ctx, kind, C.dim, 1.9f))
        row.addView(Ui.text(ctx, label, 1.45f, C.text, 500).apply {
            setPadding(Ui.u(ctx, 1.0f), 0, 0, 0)
        })
        return row
    }

    private fun showInfo(st: Station) {
        val ctx = shell.context
        val lines = listOf(
            st.name,
            "",
            "国家 / 地区：${st.countryZh}（${st.cc.uppercase()}）",
            "城市：${st.cityZh.ifEmpty { "—" }}",
            "类型：${st.genreZh}",
            "语言：${st.langZh}",
            "码率：${st.bitrate}",
            "流格式：${if (st.isHls) "HLS（m3u8）" else "直连音频流"}",
            "",
            st.url,
        )
        // 弹层容器是 WRAP_CONTENT，子项设 maxWidth 不会被采纳，会把面板压成最窄列；
        // 这里直接给面板和正文定宽。
        val panelU = 42f
        val textU = panelU - 4.0f // 左右各 2u 内边距
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, 2.0f, topAlpha = 0x2A, bottomAlpha = 0x18, borderAlpha = 0x3A)
            setPadding(Ui.u(ctx, 2.0f), Ui.u(ctx, 1.6f), Ui.u(ctx, 2.0f), Ui.u(ctx, 1.6f))
            minimumWidth = Ui.u(ctx, panelU)
        }
        panel.addView(Ui.text(ctx, "电台信息", 1.7f, C.text, 700))
        panel.addView(Ui.text(ctx, lines.joinToString("\n"), 1.35f, C.dim, 400, 20).apply {
            setPadding(0, Ui.u(ctx, 0.8f), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                Ui.u(ctx, textU), LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
        val close = Ui.text(ctx, "关闭", 1.4f, C.onAccent, 500).apply {
            background = Ui.card(ctx, C.accent, 99f)
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 2.0f), Ui.u(ctx, 0.85f), Ui.u(ctx, 2.0f), Ui.u(ctx, 0.85f))
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { shell.overlay.close() }
        }
        panel.addView(close, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = Ui.u(ctx, 1.4f)
            gravity = Gravity.END
        })
        shell.overlay.show(panel, close)
    }
}
