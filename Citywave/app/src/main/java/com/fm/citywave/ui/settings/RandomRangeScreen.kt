package com.fm.citywave.ui.settings

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.Country
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W

/**
 * 设置 · 随机听范围：多选国家。
 *
 * 只到国家一级（不做城市），是因为随机听的目的是「换换耳朵」，
 * 选到城市反而容易越听越窄。一个都不选 = 全世界。
 */
class RandomRangeScreen(private val shell: Shell) : Screen("randomRange") {

    private val ctx = shell.context
    private val picked = shell.store.randomCountries.toMutableSet()
    private val list: List<Country> = shell.repo.countryList(1)

    private lateinit var rv: RecyclerView
    private lateinit var adapter: RangeAdapter
    private lateinit var summary: TextView
    private lateinit var rangeText: TextView
    private var focusedPos = 0

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }
        val (head, right) = W.pageHeader(
            ctx, "随机听范围", "只影响「随机听」，不选就是全世界"
        )
        summary = (head.getChildAt(0) as LinearLayout).getChildAt(1) as TextView
        rangeText = Ui.text(ctx, "", 1.3f, C.accent, 500).apply {
            setPadding(0, 0, Ui.u(ctx, 1.0f), 0)
        }
        right.addView(rangeText)
        right.addView(W.smallPill(ctx, "全选") { selectAll(true) })
        right.addView(W.smallPill(ctx, "清空") { selectAll(false) }.apply {
            layoutParams = (layoutParams as LinearLayout.LayoutParams)
                .apply { leftMargin = Ui.u(ctx, 0.6f) }
        })
        right.addView(W.smallPill(ctx, "完成") { shell.pop() }.apply {
            layoutParams = (layoutParams as LinearLayout.LayoutParams)
                .apply { leftMargin = Ui.u(ctx, 0.6f) }
        })
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.0f) })

        adapter = RangeAdapter()
        rv = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, 5)
            adapter = this@RandomRangeScreen.adapter
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
            setPadding(0, 0, 0, Ui.u(ctx, 0.4f))
        }
        root.addView(rv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        refreshText()
        return root
    }

    private fun selectAll(on: Boolean) {
        picked.clear()
        if (on) list.forEach { picked += it.cc }
        shell.store.randomCountries = picked
        refreshText()
        adapter.notifyDataSetChanged()
    }

    /** 选中态就地更新：不通知 adapter 重建，否则卡片会被重新创建、焦点丢失。 */
    private fun setPicked(cc: String, on: Boolean) {
        if (on) picked += cc else picked -= cc
        shell.store.randomCountries = picked
        refreshText()
    }

    private fun refreshText() {
        val n = picked.size
        summary.text = if (n == 0) {
            "全部国家与地区 · ${list.size} 个里随便听"
        } else {
            "已选 $n 个国家 / 地区"
        }
        rangeText.text = if (n == 0) "范围 · 全世界" else "范围 · $n 个国家"
        shell.refreshChrome()
    }

    override fun onShown() {
        rv.post {
            rv.scrollToPosition(focusedPos.coerceIn(0, maxOf(0, list.size - 1)))
            rv.post {
                val h = rv.findViewHolderForAdapterPosition(focusedPos) as? RangeAdapter.H
                ((h?.itemView as? FrameLayout)?.getChildAt(0))?.requestFocus()
            }
        }
    }

    private inner class RangeAdapter : RecyclerView.Adapter<RangeAdapter.H>() {
        inner class H(val wrap: FrameLayout) : RecyclerView.ViewHolder(wrap)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): H {
            val wrap = FrameLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(ctx, 6.6f)
                )
                setPadding(Ui.u(ctx, 0.5f), 0, Ui.u(ctx, 0.5f), Ui.u(ctx, 0.9f))
            }
            return H(wrap)
        }

        override fun onBindViewHolder(holder: H, position: Int) {
            val c = list[position]
            val pos = holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position
            val tile = tile(c, picked.contains(c.cc)) { on ->
                focusedPos = pos
                setPicked(c.cc, on)
            }
            holder.wrap.removeAllViews()
            holder.wrap.addView(tile, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        override fun getItemCount(): Int = list.size
    }

    /** 单个国家卡：选中的用橙色描边 + 右上角勾。点击只重绘自己，不重建视图。 */
    private fun tile(c: Country, selected: Boolean, onToggle: (Boolean) -> Unit): View {
        var on = selected

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(ctx, 0.9f), 0, Ui.u(ctx, 0.7f), 0)
        }
        val normal = { if (on) selectedGlass() else Ui.glass(ctx, 1.5f) }
        val hot = if (on) selectedGlass(bright = true)
        else Ui.glass(ctx, 1.5f, topAlpha = 0x38, bottomAlpha = 0x18, borderAlpha = 0x66)

        val flag = Ui.FlagBox(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 2.35f), Ui.u(ctx, 1.62f))
        }
        flag.set(c.cc)
        card.addView(flag)

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(ctx, 0.75f) }
        }
        texts.addView(Ui.text(ctx, c.zh, 1.4f, C.text, 500))
        texts.addView(Ui.text(ctx, "${Ui.count(c.n)} 个电台", 1.18f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.18f), 0, 0)
        })
        card.addView(texts)

        val badge = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 2.1f), Ui.u(ctx, 2.1f))
        }
        card.addView(badge)

        // 只重画这张卡的选中态：背景、勾选圆点
        fun paint() {
            card.background = normal()
            badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (on) C.accent else 0x1AFFFFFF)
                if (!on) setStroke(Ui.u(ctx, 0.08f).coerceAtLeast(1), 0x33FFFFFF)
            }
            badge.removeAllViews()
            if (on) {
                badge.addView(Glyph(ctx, Glyph.Kind.CHECK, C.onAccent, 1.25f).apply {
                    layoutParams = FrameLayout.LayoutParams(Ui.u(ctx, 1.25f), Ui.u(ctx, 1.25f))
                        .apply { gravity = Gravity.CENTER }
                })
            }
        }
        paint()

        Ui.focusable(card)
        card.setOnClickListener {
            on = !on
            paint()
            onToggle(on)
        }
        card.setOnFocusChangeListener { v, has ->
            v.background = if (has) hot else normal()
            v.animate().scaleX(if (has) 1.02f else 1f).scaleY(if (has) 1.02f else 1f)
                .setDuration(120L).start()
        }
        return card
    }

    private fun selectedGlass(bright: Boolean = false): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Ui.withAlpha(C.accent, if (bright) 0x52 else 0x3A),
                Ui.withAlpha(C.accent, if (bright) 0x2A else 0x1C),
            )
        ).apply {
            cornerRadius = Ui.u(ctx, 1.5f).toFloat()
            setStroke(Ui.u(ctx, 0.09f).coerceAtLeast(1), Ui.withAlpha(C.accent, 0x88))
        }
}
