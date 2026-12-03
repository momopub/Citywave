package com.fm.citywave.ui.home

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.fm.citywave.model.Station
import com.fm.citywave.player.PlayerState
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W

/**
 * 首页：现在听什么（大标题 + 收藏/播放/下一个）+ 三个快捷入口 + 热门国家。
 * 排版按 tvOS 风格：留白多、层级少、播放键是唯一视觉焦点。
 */
class HomeScreen(private val shell: Shell) : Screen("home") {

    private val ctx = shell.context

    private lateinit var title: TextView
    private lateinit var meta: TextView
    private lateinit var liveRow: LinearLayout
    private lateinit var liveGlyph: Glyph
    private lateinit var liveText: TextView
    private lateinit var hint: TextView
    private lateinit var favGlyph: Glyph
    private lateinit var favLabel: TextView
    private lateinit var playGlyph: Glyph
    private lateinit var playLabel: TextView
    private lateinit var playButton: View
    private lateinit var recentRow: LinearLayout
    private var recentsSig: String? = null
    private var firstShow = true

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }

        // ---------------------------------------------------------- hero
        val hero = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        hero.addView(Ui.text(ctx, "现在听什么？", 1.6f, C.dim, 400))
        title = Ui.text(ctx, "随机听", 3.9f, C.text, 700).apply {
            setPadding(0, Ui.u(ctx, 0.28f), 0, 0)
        }
        hero.addView(title)

        val metaRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.u(ctx, 0.4f), 0, 0)
        }
        metaRow.addView(Glyph(ctx, Glyph.Kind.PIN, C.accent, 1.5f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.5f), Ui.u(ctx, 1.5f))
        })
        meta = Ui.text(ctx, "全世界", 1.55f, C.text, 400).apply {
            setPadding(Ui.u(ctx, 0.5f), 0, 0, 0)
        }
        metaRow.addView(meta)

        liveRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 1.1f), 0, 0, 0)
        }
        liveGlyph = Glyph(ctx, Glyph.Kind.EQUALIZER, C.accent, 1.4f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.4f), Ui.u(ctx, 1.4f))
        }
        liveText = Ui.text(ctx, "", 1.5f, C.accent, 500).apply {
            setPadding(Ui.u(ctx, 0.45f), 0, 0, 0)
        }
        liveRow.addView(liveGlyph)
        liveRow.addView(liveText)
        metaRow.addView(liveRow)
        hero.addView(metaRow)

        hint = Ui.text(ctx, "", 1.45f, Ui.dim(C.dim, 0.9f), 400).apply {
            setPadding(0, Ui.u(ctx, 0.55f), 0, 0)
        }
        hero.addView(hint)

        // 收藏 / 播放 / 下一个
        val controls = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(0, Ui.u(ctx, 0.7f), 0, 0)
            clipChildren = false
        }
        // 三个按钮共用同一个方形槽：圆心、文字都在同一条水平线上。
        val slot = 7.6f
        val fav = W.circleAction(
            ctx, Glyph.Kind.HEART, "收藏", 4.35f, 2.0f, { toggleFav() },
            slotU = slot,
        )
        favGlyph = findGlyph(fav)
        favLabel = fav.getChildAt(fav.childCount - 1) as TextView
        controls.addView(fav)

        val play = W.circleAction(
            ctx, Glyph.Kind.PLAY, "播放", 6.15f, 2.85f, { shell.togglePlay() },
            filled = true, glow = true, labelColor = C.accent, labelU = 1.4f,
            slotU = slot,
        )
        playButton = findClickable(play) ?: play
        playGlyph = findGlyph(play)
        playLabel = play.getChildAt(play.childCount - 1) as TextView
        controls.addView(play, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = Ui.u(ctx, 2.6f) })

        val next = W.circleAction(
            ctx, Glyph.Kind.NEXT, "下一个", 4.35f, 2.0f, { shell.stepStation(1) },
            slotU = slot,
        )
        controls.addView(next, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = Ui.u(ctx, 2.6f) })
        hero.addView(controls)
        root.addView(hero)

        // 多余的竖向空间留在这里：上面 hero 顶到内容高度，下面快捷入口贴底。
        root.addView(View(ctx), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // ---------------------------------------------------------- 快捷入口
        val quick = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val entries = listOf(
            Triple(Glyph.Kind.SHUFFLE, C.accent, "随机听" to "在全世界发现新的声音"),
            Triple(Glyph.Kind.HEART_FILL, C.blue, "我的收藏" to "收听你喜欢的电台"),
            Triple(Glyph.Kind.GLOBE, C.green, "探索国家" to "发现全球各地的电台"),
        )
        entries.forEachIndexed { i, (kind, tint, labels) ->
            val action = when (i) {
                0 -> ({ shell.randomPlay() })
                1 -> ({ shell.openRoot("favorites") })
                else -> ({ shell.openRoot("countries") })
            }
            val card = W.quickCard(ctx, kind, tint, labels.first, labels.second, action)
            quick.addView(card, LinearLayout.LayoutParams(0, Ui.u(ctx, 6.7f), 1f).apply {
                if (i > 0) leftMargin = Ui.u(ctx, 1.2f)
            })
        }
        root.addView(quick, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.u(ctx, 0.95f) })

        // ---------------------------------------------------------- 最近收听
        val recentHead = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.u(ctx, 0.8f), 0, Ui.u(ctx, 0.4f))
        }
        recentHead.addView(Ui.text(ctx, "最近收听", 1.72f, C.text, 600))
        recentHead.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        recentHead.addView(W.smallPill(ctx, "全部记录") { shell.openRoot("recents") })
        root.addView(recentHead)

        recentRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(recentRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        refreshRecents()
        return root
    }

    /** 最近收听：最多 5 张。列表变了才重建，免得顺手把焦点也弄丢。 */
    private fun refreshRecents() {
        if (!::recentRow.isInitialized) return
        // 焦点还在这一排里时不重建，免得刚播完就把焦点弄丢
        if (recentRow.findFocus() != null) return
        val recents = shell.store.recents()
        val sig = recents.joinToString("|") { "${it.id}@${it.ts}" }
        if (sig == recentsSig) return
        recentsSig = sig
        recentRow.removeAllViews()

        if (recents.isEmpty()) {
            recentRow.addView(Ui.text(
                ctx, "听过一个台之后，这里会留下最近收听的电台", 1.36f, C.dim, 400
            ).apply {
                background = Ui.glass(ctx, 1.5f)
                setPadding(Ui.u(ctx, 1.2f), 0, Ui.u(ctx, 1.2f), 0)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 5.3f)
            ))
            return
        }

        val pool = recents.map { shell.repo.saved(it) }
        pool.take(5).forEachIndexed { i, st ->
            val place = listOf(st.cityZh, st.countryZh).filter { it.isNotEmpty() }
                .joinToString(" · ")
            val tile = W.recentTile(ctx, st.cc, st.name, place) { play(st, pool) }
            recentRow.addView(tile, LinearLayout.LayoutParams(0, Ui.u(ctx, 5.3f), 1f).apply {
                if (i > 0) leftMargin = Ui.u(ctx, 1.0f)
            })
        }
        // 不满 5 个时补几个空的占位，免得剩下几张卡被拉宽
        for (i in pool.size until 5) {
            recentRow.addView(View(ctx), LinearLayout.LayoutParams(0, Ui.u(ctx, 5.3f), 1f).apply {
                leftMargin = Ui.u(ctx, 1.0f)
            })
        }
    }

    // -------------------------------------------------------------- 状态同步

    /**
     * 按钮现在的层级是 槽 → 圆 → 图标（带柔光的还多一个光晕兄弟节点），
     * 所以别再按下标取，直接按类型找，加层级也不会崩。
     */
    private fun findGlyph(view: View): Glyph {
        if (view is Glyph) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val hit = runCatching { findGlyph(view.getChildAt(i)) }.getOrNull()
                if (hit != null) return hit
            }
        }
        error("按钮里没有找到图标")
    }

    private fun findClickable(view: View): View? {
        if (view.isClickable) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val hit = findClickable(view.getChildAt(i))
                if (hit != null) return hit
            }
        }
        return null
    }

    private fun heroStation(): Station? = shell.player.current ?: shell.lastStationOrNull

    private fun toggleFav() {
        val st = heroStation() ?: run {
            shell.toast("还没有可以收藏的电台")
            return
        }
        shell.toggleFavorite(st)
    }

    /** 首页点「最近收听」的卡片：把这个台连同最近记录一起排进播放队列。 */
    private fun play(st: Station, pool: List<Station>) {
        shell.player.play(st, saved = pool)
        val saved = shell.repo.toSaved(st)
        shell.store.lastStation = saved
        shell.store.pushRecent(saved)
        shell.refreshChrome()
    }

    override fun onShown() {
        refresh()
        if (firstShow) {
            firstShow = false
            playButton.post { playButton.requestFocus() }
        } else {
            playButton.post { if (playButton.rootView.findFocus() == null) playButton.requestFocus() }
        }
    }

    override fun onChromeChanged() = refresh()

    fun refresh() {
        if (!::title.isInitialized) return
        val playing = shell.player.current
        val st = playing ?: shell.lastStationOrNull
        val state = shell.player.state

        if (st == null) {
            title.text = "随机听"
            meta.text = "全世界"
            showLive("", false)
            hint.text = "按确定，随机落一个台"
        } else {
            title.text = st.name
            val city = if (st.cityZh.isNotEmpty()) " · ${st.cityZh}" else ""
            meta.text = "${st.countryZh}$city"
            val live = when {
                playing == null -> "上次播放"
                state == PlayerState.LIVE -> "直播中"
                state == PlayerState.CONNECTING -> "正在连接"
                state == PlayerState.PAUSED -> "已暂停"
                state == PlayerState.FAILED -> "播不出来"
                else -> "上次播放"
            }
            showLive(live, playing != null && state == PlayerState.LIVE)
            hint.text = if (playing == null) "继续收听你上次播放的电台" else st.genreZh
        }

        val fav = st != null && shell.store.isFavorite(st.id, st.url)
        favGlyph.kind = if (fav) Glyph.Kind.HEART_FILL else Glyph.Kind.HEART
        favGlyph.tint = if (fav) C.accent else C.dim
        favGlyph.invalidate()
        favLabel.setTextColor(if (fav) C.accent else C.dim)

        val active = playing != null && (state == PlayerState.LIVE || state == PlayerState.CONNECTING)
        playGlyph.kind = if (active) Glyph.Kind.PAUSE else Glyph.Kind.PLAY
        playGlyph.invalidate()
        playLabel.text = if (active) "暂停" else "播放"

        refreshRecents()
    }

    private fun showLive(text: String, accent: Boolean) {
        liveText.text = text
        liveText.setTextColor(if (accent) C.accent else C.dim)
        liveGlyph.tint = if (accent) C.accent else C.dim
        liveGlyph.invalidate()
        liveRow.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }
}
