package com.fm.citywave.ui.settings

import android.graphics.drawable.GradientDrawable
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
    private lateinit var rangeHint: TextView
    private lateinit var screenHint: TextView
    private lateinit var screenPills: LinearLayout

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
            setPadding(0, 0, 0, Ui.u(ctx, 0.55f))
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

        // ---------------------------------------------------------- 播放与屏幕
        left.addView(Ui.text(ctx, "播放与屏幕", 1.5f, C.dim, 500).apply {
            setPadding(0, Ui.u(ctx, 0.45f), 0, Ui.u(ctx, 0.35f))
        })

        val rangeRow = action(
            "随机听范围", Glyph.Kind.GLOBE, "",
            // push 而不是 openRoot：这样「完成 / 返回」能回到设置页
            { shell.push(RandomRangeScreen(shell)) }
        )
        rangeHint = ((rangeRow.getChildAt(1) as LinearLayout).getChildAt(1)) as TextView
        left.addView(rangeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 3.9f)
        ).apply { bottomMargin = Ui.u(ctx, 0.45f) })

        val screenBox = screenRow()
        screenHint = ((screenBox.getChildAt(0) as LinearLayout).getChildAt(1)) as TextView
        screenPills = screenBox.getChildAt(1) as LinearLayout
        left.addView(screenBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 3.9f)
        ))
        left.addView(View(ctx), LinearLayout.LayoutParams(0, 0, 1f))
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
            setPadding(0, Ui.u(ctx, 0.18f), 0, Ui.u(ctx, 0.18f))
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

    /** 从「随机听范围」返回时，把面板上的提示重新读一遍。 */
    override fun onShown() = refresh()

    // ---------------------------------------------------------------- 屏保

    private companion object {
        /** value 是分钟数，0 = 关闭。 */
        val SCREEN_OPTIONS = listOf(
            0 to "关闭", 2 to "2 分钟", 10 to "10 分钟", 30 to "30 分钟",
        )
    }

    /** 「无操作进屏保」这一行：左边标题 + 右边四个档位。 */
    private fun screenRow(): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glass(ctx, 1.4f)
            setPadding(Ui.u(ctx, 1.3f), 0, Ui.u(ctx, 1.0f), 0)
        }
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(Ui.text(ctx, "无操作进屏保", 1.45f, C.text, 500))
        texts.addView(Ui.text(ctx, "", 1.24f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.16f), 0, 0)
        })
        box.addView(texts)

        val pills = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        SCREEN_OPTIONS.forEach { (min, label) ->
            val pill = option(label, min) { setScreensaver(min) }
            pills.addView(pill, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 2.75f)
            ).apply { leftMargin = Ui.u(ctx, 0.5f) })
        }
        box.addView(pills)
        return box
    }

    private fun option(label: String, value: Int, onClick: () -> Unit): TextView =
        Ui.text(ctx, label, 1.3f, C.text, 500).apply {
            tag = value
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 1.0f), 0, Ui.u(ctx, 1.0f), 0)
            Ui.focusable(this)
            setOnClickListener { onClick() }
            setOnFocusChangeListener { v, has ->
                v.animate().scaleX(if (has) 1.06f else 1f).scaleY(if (has) 1.06f else 1f)
                    .setDuration(120L).start()
                paintOption(v as TextView, v.tag as Int, has)
            }
            paintOption(this, value, false)
        }

    private fun paintOption(v: TextView, value: Int, focused: Boolean) {
        val on = shell.store.screensaverMinutes == value
        v.background = when {
            on -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFFF7C5A.toInt(), 0xFFF0512F.toInt())
            ).apply { cornerRadius = Ui.u(ctx, 99f).toFloat() }

            focused -> Ui.glass(ctx, 99f, topAlpha = 0x3C, bottomAlpha = 0x22, borderAlpha = 0x66)
            else -> Ui.glass(ctx, 99f)
        }
        v.setTextColor(if (on) C.onAccent else C.text)
    }

    private fun setScreensaver(minutes: Int) {
        shell.store.screensaverMinutes = minutes
        refresh()
        // 立刻按新档位重排倒计时
        shell.refreshChrome()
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

        if (::rangeHint.isInitialized) {
            val n = shell.store.randomCountries.size
            rangeHint.text = if (n == 0) "全世界 · 点开可多选国家" else "已选 $n 个国家 / 地区"
        }
        if (::screenHint.isInitialized) {
            val min = shell.store.screensaverMinutes
            val label = SCREEN_OPTIONS.firstOrNull { it.first == min }?.second ?: "${min} 分钟"
            screenHint.text = "当前：$label"
            if (::screenPills.isInitialized) {
                for (i in 0 until screenPills.childCount) {
                    val v = screenPills.getChildAt(i) as TextView
                    paintOption(v, v.tag as Int, v.isFocused)
                }
            }
        }
    }
}
