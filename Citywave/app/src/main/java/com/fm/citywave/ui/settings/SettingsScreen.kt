package com.fm.citywave.ui.settings

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.fm.citywave.BuildConfig
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.confirm

class SettingsScreen(private val shell: Shell) : Screen("settings") {

    private val ctx = shell.context
    private lateinit var statsValue: TextView
    private lateinit var kindValue: TextView
    private lateinit var storeValue: TextView

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }

        val (head, _) = com.fm.citywave.ui.W.pageHeader(
            ctx, "设置", "关于、数据与本地存储"
        )
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.2f) })

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val left = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, 1.6f)
            setPadding(Ui.u(ctx, 1.6f), Ui.u(ctx, 1.4f), Ui.u(ctx, 1.6f), Ui.u(ctx, 1.4f))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.1f)
        }
        left.addView(Ui.text(ctx, "版本与数据", 1.5f, C.dim, 500).apply {
            setPadding(0, 0, 0, Ui.u(ctx, 0.8f))
        })
        left.addView(infoRow("版本", "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"))
        left.addView(infoRow("数据版本", shell.repo.builtAt.ifEmpty { "—" }))
        val statsRow = infoRow("数据统计", "")
        statsValue = statsRow.getChildAt(1) as TextView
        left.addView(statsRow)
        val kindRow = infoRow("分类", "")
        kindValue = kindRow.getChildAt(1) as TextView
        left.addView(kindRow)
        val storeRow = infoRow("本地存储", "")
        storeValue = storeRow.getChildAt(1) as TextView
        left.addView(storeRow)
        left.addView(View(ctx), LinearLayout.LayoutParams(0, 0, 1f))
        left.addView(Ui.text(
            ctx,
            "数据随应用内置，离线也能翻国家、城市和收藏；播放需要联网。",
            1.35f, Ui.dim(C.dim, 0.9f), 400, 2
        ))
        body.addView(left)

        val right = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f).apply {
                leftMargin = Ui.u(ctx, 1.1f)
            }
        }
        right.addView(Ui.text(ctx, "数据管理", 1.5f, C.dim, 500).apply {
            setPadding(Ui.u(ctx, 0.3f), 0, 0, Ui.u(ctx, 0.7f))
        })

        val favAction = action("清空收藏", Glyph.Kind.STAR, "只删本机收藏，不影响任何电台") {
            confirm("清空收藏", "收藏的 ${shell.store.favorites().size} 个电台会被删除，不能撤销。") {
                shell.store.clearFavorites()
                shell.toast("已清空收藏")
                refresh()
                shell.refreshChrome()
            }
        }
        right.addView(favAction, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 5.0f)
        ).apply { bottomMargin = Ui.u(ctx, 0.7f) })

        val recentAction = action("清空最近", Glyph.Kind.HISTORY, "清掉「最近听过」，首页会变成空状态") {
            confirm("清空最近", "最近听过的 ${shell.store.recents().size} 条记录会被删除。") {
                shell.store.clearRecents()
                shell.toast("已清空最近")
                refresh()
                shell.refreshChrome()
            }
        }
        right.addView(recentAction, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 5.0f)
        ))

        right.addView(Ui.text(ctx, "音频输出", 1.5f, C.dim, 500).apply {
            setPadding(Ui.u(ctx, 0.3f), Ui.u(ctx, 1.2f), 0, Ui.u(ctx, 0.5f))
        })
        right.addView(Ui.text(
            ctx,
            "声音由电视当前的输出设备决定（电视扬声器、HDMI ARC、光纤、蓝牙）。" +
                "本应用不做二次音量控制，遥控器音量键直接调电视音量。" +
                "按 Home 退出后播放继续，通知栏可以暂停。",
            1.35f, C.dim, 400, 6
        ).apply {
            background = Ui.glass(ctx, 1.4f)
            setPadding(Ui.u(ctx, 1.2f), Ui.u(ctx, 1.0f), Ui.u(ctx, 1.2f), Ui.u(ctx, 1.0f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        })
        body.addView(right)
        root.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        refresh()
        return root
    }

    private fun infoRow(label: String, value: String): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.u(ctx, 0.45f), 0, Ui.u(ctx, 0.45f))
        }
        box.addView(Ui.text(ctx, label, 1.35f, C.dim, 400).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 8.2f), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        box.addView(Ui.text(ctx, value, 1.4f, C.text, 500).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        return box
    }

    private fun action(
        label: String, icon: Glyph.Kind, hint: String, onClick: () -> Unit
    ): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 1.3f), 0, Ui.u(ctx, 1.3f), 0)
            Ui.attachFocus(this, 1.4f, scale = 1.012f)
            setOnClickListener { onClick() }
        }
        box.addView(Glyph(ctx, icon, C.accent, 2.0f))
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.u(ctx, 1.0f), 0, 0, 0)
        }
        texts.addView(Ui.text(ctx, label, 1.45f, C.text, 500))
        texts.addView(Ui.text(ctx, hint, 1.24f, C.dim, 400))
        box.addView(texts, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))
        return box
    }

    private fun confirm(title: String, message: String, onOk: () -> Unit) {
        shell.overlay.confirm(title, message, "确认", onOk)
    }

    private fun refresh() {
        val favs = shell.store.favorites().size
        val recents = shell.store.recents().size
        statsValue.text = String.format(
            "%,d 个电台 · %d 个国家与地区", shell.repo.total, shell.repo.countries.size
        )
        kindValue.text = String.format(
            "%d 个类型 · %d 种语言 · %,d 个 HLS",
            shell.repo.genres.size, shell.repo.langs.size, shell.repo.hlsTotal
        )
        storeValue.text = "收藏 $favs 个 · 最近 $recents 条"
    }
}
