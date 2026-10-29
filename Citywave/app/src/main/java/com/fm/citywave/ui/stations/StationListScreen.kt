package com.fm.citywave.ui.stations

import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.Station
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui

class StationListScreen(
    private val shell: Shell,
    tag: String,
    private val title: String,
    private val subtitle: String,
    private val indices: IntArray? = null,
    private val saved: List<Station>? = null,
    private val empty: String = "这里没有电台",
    private val chips: List<String> = emptyList(),
) : Screen(tag) {

    private val ctx = shell.context
    private lateinit var rv: RecyclerView
    private lateinit var footer: TextView
    private lateinit var range: TextView
    private lateinit var adapter: StationAdapter
    private var focusedPos = 0
    private var firstShow = true

    private val count: Int = indices?.size ?: saved?.size ?: 0

    private fun stationAt(pos: Int): Station =
        indices?.let { shell.repo.station(it[pos]) } ?: saved!![pos]

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }

        val (head, right) = com.fm.citywave.ui.W.pageHeader(ctx, title, subtitle)
        range = Ui.text(ctx, if (count > 0) "1–5 / $count" else "0", 1.2f, C.dim, 400).apply {
            setPadding(0, 0, Ui.u(ctx, 1.0f), 0)
        }
        right.addView(range)
        chips.forEachIndexed { i, label ->
            val chip = Ui.chip(ctx, label, i == 0).apply {
                val normal = background
                val hot = com.fm.citywave.ui.Ui.glass(
                    ctx, 99f, topAlpha = 0x3A, bottomAlpha = 0x20, borderAlpha = 0x55
                )
                isFocusable = true
                isFocusableInTouchMode = true
                setOnFocusChangeListener { v, has -> if (!has) v.background = normal else v.background = hot }
            }
            right.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 3.05f)
            ).apply { if (i > 0) leftMargin = Ui.u(ctx, 0.55f) })
        }
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.0f) })

        if (count == 0) {
            root.addView(FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
                addView(Ui.text(ctx, empty, 1.55f, C.dim, 400).apply {
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply { gravity = Gravity.CENTER }
                })
            })
            return root
        }

        rv = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            val a = StationAdapter(
                ctx, count,
                { stationAt(it) },
                { shell.store.isFavorite(it.id, it.url) },
                { pos, st -> play(pos, st) },
                { pos -> focusedPos = pos; updateRange() },
            )
            adapter = a
            this@StationListScreen.adapter = a
            itemAnimator = null
            setHasFixedSize(true)
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
            setPadding(0, 0, 0, 0)
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) = updateRange()
            })
        }
        root.addView(rv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        footer = Ui.text(ctx, "", 1.3f, C.dim, 400).apply {
            setPadding(Ui.u(ctx, 0.3f), Ui.u(ctx, 0.55f), 0, 0)
        }
        root.addView(footer)
        updateFooter()
        return root
    }

    override fun onShown() {
        if (count == 0) return
        adapter.notifyDataSetChanged()
        updateFooter()
        if (firstShow) {
            firstShow = false
            focusedPos = 0
        }
        rv.post {
            rv.scrollToPosition(focusedPos)
            rv.post { focusAt(focusedPos) }
        }
    }

    private fun focusAt(pos: Int) {
        val holder = rv.findViewHolderForAdapterPosition(pos)
        val wrap = holder?.itemView as? FrameLayout
        (wrap?.getChildAt(0) as? StationRow)?.requestFocus()
        updateRange()
    }

    private fun updateRange() {
        val lm = rv.layoutManager as? LinearLayoutManager ?: return
        val first = lm.findFirstVisibleItemPosition()
        val last = lm.findLastVisibleItemPosition()
        if (first >= 0 && last >= 0) range.text = "${first + 1}–${last + 1} / $count"
    }

    private fun updateFooter() {
        footer.text = if (count > 5) "还有 ${count - 5} 个 · 向下滚动" else "共 $count 个"
    }

    private fun play(pos: Int, st: Station = stationAt(pos)) {
        shell.player.play(st, indices, saved)
        shell.store.lastStation = shell.repo.toSaved(st)
        shell.store.pushRecent(shell.repo.toSaved(st))
        shell.refreshChrome()
    }

    /**
     * 列表占满整行宽度：右没有去处，左交回系统（回左侧导航栏）。
     * 上下只由 RecyclerView 自己处理，左右不再承担「上一条 / 下一条」。
     */
    override fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (rv.findFocus() !is StationRow) return false
        return event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
    }

    override fun onLongCenter(): Boolean {
        if (count == 0) return false
        shell.showTools(stationAt(focusedPos))
        return true
    }

    fun refreshFavorites() {
        if (count > 0) adapter.notifyDataSetChanged()
    }
}
