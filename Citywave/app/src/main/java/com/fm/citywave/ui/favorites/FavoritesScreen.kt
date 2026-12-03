package com.fm.citywave.ui.favorites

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
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W
import com.fm.citywave.ui.stations.StationAdapter
import com.fm.citywave.ui.stations.StationRow

/** 我的收藏：列表 + 排序 + 收藏内随机听。 */
class FavoritesScreen(private val shell: Shell) : Screen("favorites") {

    private val ctx = shell.context
    private var newestFirst = true
    private var items: List<Station> = emptyList()
    private var signature = ""
    private var focusedPos = 0

    private lateinit var rv: RecyclerView
    private lateinit var adapter: StationAdapter
    private lateinit var sortChip: TextView
    private lateinit var range: TextView
    private lateinit var subtitle: TextView
    private lateinit var emptyBox: LinearLayout

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }
        val (head, right) = W.pageHeader(ctx, "我的收藏", "收藏的电台会存在本机，换台也不丢")
        subtitle = (head.getChildAt(0) as LinearLayout).getChildAt(1) as TextView
        range = Ui.text(ctx, "", 1.24f, C.dim, 400).apply {
            setPadding(0, 0, Ui.u(ctx, 1.0f), 0)
        }
        right.addView(range)
        sortChip = W.smallPill(ctx, sortLabel()) {
            newestFirst = !newestFirst
            refresh()
        }
        right.addView(sortChip)
        right.addView(W.smallPill(ctx, "随机听收藏") { playRandom() }.apply {
            layoutParams = (layoutParams as LinearLayout.LayoutParams)
                .apply { leftMargin = Ui.u(ctx, 0.6f) }
        })
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.1f) })

        val body = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        }
        adapter = StationAdapter(
            ctx, 0,
            { pos -> items[pos] },
            { shell.store.isFavorite(it.id, it.url) },
            { _, st -> play(st) },
            { pos ->
                focusedPos = pos
                updateRange()
            },
        )
        rv = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = this@FavoritesScreen.adapter
            itemAnimator = null
            setHasFixedSize(true)
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) = updateRange()
            })
        }
        body.addView(rv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        emptyBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        emptyBox.addView(Glyph(ctx, Glyph.Kind.HEART, Ui.dim(C.dim, 0.5f), 5.2f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 5.2f), Ui.u(ctx, 5.2f))
        })
        emptyBox.addView(Ui.text(ctx, "还没有收藏的电台", 2.0f, C.text, 600).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.u(ctx, 1.1f), 0, 0)
        })
        emptyBox.addView(Ui.text(ctx, "在任意电台长按确定，选「收藏这个台」", 1.36f, C.dim, 400).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.u(ctx, 0.7f), 0, 0)
        })
        body.addView(emptyBox, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })

        root.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        refresh()
        return root
    }

    private fun sortLabel() = if (newestFirst) "按收藏时间 · 新→旧" else "按收藏时间 · 旧→新"

    private fun signature(): String =
        shell.store.favorites().joinToString("|") { "${it.id}@${it.ts}" }

    private fun refresh() {
        val saved = shell.store.favorites()
        signature = saved.joinToString("|") { "${it.id}@${it.ts}" }
        items = (if (newestFirst) saved.sortedByDescending { it.ts } else saved.sortedBy { it.ts })
            .map { shell.repo.saved(it) }
        focusedPos = focusedPos.coerceIn(0, maxOf(0, items.size - 1))
        adapter.count = items.size
        adapter.notifyDataSetChanged()
        sortChip.text = sortLabel()
        subtitle.text = if (items.isEmpty()) {
            "收藏的电台会存在本机，换台也不丢"
        } else {
            "共 ${items.size} 个电台 · 长按确定可以取消收藏"
        }
        emptyBox.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        rv.visibility = if (items.isEmpty()) View.INVISIBLE else View.VISIBLE
        updateRange()
    }

    private fun updateRange() {
        val lm = rv.layoutManager as? LinearLayoutManager ?: return
        val first = lm.findFirstVisibleItemPosition()
        val last = lm.findLastVisibleItemPosition()
        range.text = if (first >= 0 && last >= 0 && items.isNotEmpty()) {
            "${first + 1}–${last + 1} / ${items.size}"
        } else ""
    }

    private fun play(st: Station) {
        shell.player.play(st, saved = items)
        val saved = shell.repo.toSaved(st)
        shell.store.lastStation = saved
        shell.store.pushRecent(saved)
        shell.refreshChrome()
    }

    private fun playRandom() {
        if (items.isEmpty()) {
            shell.toast("还没有收藏")
            return
        }
        val st = items.random()
        focusedPos = items.indexOf(st).coerceAtLeast(0)
        rv.scrollToPosition(focusedPos)
        play(st)
    }

    override fun onShown() {
        if (items.isEmpty()) return
        rv.post {
            rv.scrollToPosition(focusedPos)
            rv.post {
                val holder = rv.findViewHolderForAdapterPosition(focusedPos)
                ((holder?.itemView as? FrameLayout)?.getChildAt(0) as? StationRow)?.requestFocus()
            }
        }
    }

    override fun onChromeChanged() {
        if (items.isNotEmpty() && signature() != signature) refresh()
    }

    /** 整行列表：右边没有去处，左右都不换台，交给列表自己。 */
    override fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (items.isEmpty()) return false
        if (rv.findFocus() !is StationRow) return false
        return event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
    }

    override fun onLongCenter(): Boolean {
        if (items.isEmpty()) return false
        shell.showTools(items[focusedPos.coerceIn(0, items.size - 1)])
        return true
    }
}
