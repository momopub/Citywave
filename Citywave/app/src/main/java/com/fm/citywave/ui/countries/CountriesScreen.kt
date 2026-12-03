package com.fm.citywave.ui.countries

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.Country
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W
import com.fm.citywave.ui.cities.CitiesScreen

/** 国家与地区：五列网格，国家卡片只放国旗、名称、电台数。 */
class CountriesScreen(private val shell: Shell) : Screen("countries") {

    private val ctx = shell.context
    private var sortMode = shell.store.countrySort
    private var list: List<Country> = emptyList()
    private lateinit var rv: RecyclerView
    private lateinit var adapter: CountryAdapter
    private lateinit var sortChip: android.widget.TextView
    private var focusedPos = 0

    override fun build(): View {
        val root = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            isFocusable = false
        }
        val (head, right) = W.pageHeader(
            ctx, "国家与地区",
            "${shell.repo.countries.size} 个国家与地区 · ${fmt(shell.repo.total)} 个电台"
        )
        sortChip = W.smallPill(ctx, sortLabel()) {
            sortMode = (sortMode + 1) % 3
            shell.store.countrySort = sortMode
            sortChip.text = sortLabel()
            rebuild()
        }
        right.addView(sortChip)
        right.addView(W.smallPill(ctx, "搜索") { shell.openRoot("search") }.apply {
            layoutParams = (layoutParams as android.widget.LinearLayout.LayoutParams)
                .apply { leftMargin = Ui.u(ctx, 0.6f) }
        })
        root.addView(head, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.1f) })

        adapter = CountryAdapter()
        rv = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, 5)
            adapter = this@CountriesScreen.adapter
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
            setPadding(0, 0, 0, Ui.u(ctx, 0.4f))
        }
        root.addView(rv, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        rebuild()
        return root
    }

    private inner class CountryAdapter : RecyclerView.Adapter<CountryAdapter.H>() {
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
            val country = list[position]
            val tile = W.countryTile(
                ctx, country.cc, country.zh, country.n,
                onClick = { open(country) },
                onFocus = { focusedPos = holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position },
            )
            holder.wrap.removeAllViews()
            holder.wrap.addView(tile, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        override fun getItemCount(): Int = list.size
    }

    private fun open(country: Country) {
        shell.store.lastCountry = country.cc
        shell.push(CitiesScreen(shell, country.cc))
    }

    private fun rebuild() {
        list = shell.repo.countryList(sortMode)
        adapter.notifyDataSetChanged()
    }

    override fun onShown() {
        rv.post {
            val pos = focusedPos.coerceIn(0, maxOf(0, list.size - 1))
            rv.scrollToPosition(pos)
            rv.post {
                val holder = rv.findViewHolderForAdapterPosition(pos) as? CountryAdapter.H
                ((holder?.itemView as? FrameLayout)?.getChildAt(0))?.requestFocus()
            }
        }
    }

    private fun sortLabel() = when (sortMode) {
        1 -> "排序 · 按电台数"
        2 -> "排序 · 按名称"
        else -> "排序 · 常用优先"
    }

    private fun fmt(n: Int) = String.format("%,d", n)
}
