package com.fm.citywave.ui.cities

import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.City
import com.fm.citywave.model.Station
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W
import com.fm.citywave.ui.stations.StationListScreen

/** 城市页：左边城市/地区列表，右边预览该分组的前几个台。 */
class CitiesScreen(private val shell: Shell, private val cc: String) : Screen("cities") {

    private val ctx = shell.context
    private val country = shell.repo.country(cc)
    private var onlyCities = false
    private var byCount = true
    private var allCities: List<City> = emptyList()
    private lateinit var listRv: RecyclerView
    private lateinit var listAdapter: CityAdapter
    private lateinit var previewTitle: TextView
    private lateinit var previewBox: LinearLayout
    private lateinit var listFoot: TextView
    private val previewRows = ArrayList<View>()
    private var focusedPos = 0

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }

        val (head, right) = W.pageHeader(
            ctx, country?.zh ?: cc,
            "${fmt(country?.n ?: 0)} 个电台 · ${shell.repo.cities(cc).size} 个城市 / 地区"
        )
        val sort = W.smallPill(ctx, if (byCount) "按电台数" else "按名称") {
            byCount = !byCount
            refreshList()
        }
        right.addView(sort)
        val only = W.smallPill(ctx, if (onlyCities) "只看城市 · 开" else "只看城市") {
            onlyCities = !onlyCities
            refreshList()
        }
        right.addView(only, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 3.0f)
        ).apply { leftMargin = Ui.u(ctx, 0.6f) })
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.1f) })

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        // 左：城市列表
        val leftPanel = W.glassBox(ctx, 1.6f, 1.0f).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.05f)
        }
        leftPanel.addView(Ui.text(ctx, "选择城市或地区", 1.45f, C.dim, 500).apply {
            setPadding(Ui.u(ctx, 0.4f), 0, 0, Ui.u(ctx, 0.7f))
        })
        listAdapter = CityAdapter(
            onFocus = { pos ->
                focusedPos = pos
                if (pos in allCities.indices) showPreview(allCities[pos])
            },
            onClick = { pos -> if (pos in allCities.indices) open(allCities[pos]) },
        )
        listRv = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = listAdapter
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
        }
        leftPanel.addView(listRv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        listFoot = Ui.text(ctx, "", 1.24f, C.dim, 400).apply {
            setPadding(Ui.u(ctx, 0.4f), Ui.u(ctx, 0.5f), 0, 0)
        }
        leftPanel.addView(listFoot)
        body.addView(leftPanel)

        // 右：预览
        val rightPanel = W.glassBox(ctx, 1.6f, 1.0f).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f)
                .apply { leftMargin = Ui.u(ctx, 1.1f) }
        }
        previewTitle = Ui.text(ctx, "电台预览", 1.45f, C.dim, 500).apply {
            setPadding(Ui.u(ctx, 0.4f), 0, 0, Ui.u(ctx, 0.7f))
        }
        rightPanel.addView(previewTitle)
        previewBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        rightPanel.addView(previewBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        rightPanel.addView(Ui.text(ctx, "按确定进入完整列表", 1.24f, C.dim, 400).apply {
            setPadding(Ui.u(ctx, 0.4f), Ui.u(ctx, 0.5f), 0, 0)
        })
        body.addView(rightPanel)
        root.addView(body)

        refreshList()
        return root
    }

    private fun refreshList() {
        val raw = shell.repo.cities(cc)
        var list = raw.filter { !onlyCities || it.kind == "city" }
            .let { if (byCount) it.sortedByDescending { c -> c.n } else it.sortedBy { c -> c.name } }
        // 「其他与全国」永远最后
        list = list.filter { !it.isOthers } + list.filter { it.isOthers }
        allCities = list
        listAdapter.submit(allCities)
        listFoot.text = if (allCities.size > 5) "共 ${allCities.size} 个 · 向下继续滚动" else "共 ${allCities.size} 个"
        if (allCities.isNotEmpty()) {
            focusedPos = focusedPos.coerceIn(0, allCities.size - 1)
            showPreview(allCities[focusedPos])
        } else {
            previewTitle.text = "这个国家没有城市数据"
            previewBox.removeAllViews()
        }
    }

    private fun showPreview(city: City) {
        previewTitle.text = "${city.name} · ${city.n} 个电台"
        val indices = shell.repo.cityStations(cc, city.index)
        previewBox.removeAllViews()
        previewRows.clear()
        // 右侧面板高度固定：一屏只放 4 行，多出来的用「还有 N 个」带过，
        // 否则最后一行会被面板底边切掉一半。
        val room = 4
        indices.take(room).forEach { idx ->
            val row = previewRow(shell.repo.station(idx)) {
                // 遥控器在预览行上按确定：直接播这个台，队列就是本城市这一组
                shell.playStation(shell.repo.station(idx), indices)
            }
            previewRows.add(row)
            previewBox.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 4.3f)
            ).apply { bottomMargin = Ui.u(ctx, 0.55f) })
        }
        if (indices.size > room) {
            previewBox.addView(Ui.text(ctx, "还有 ${indices.size - room} 个", 1.2f, C.dim, 400))
        }
        if (indices.isEmpty()) {
            previewBox.addView(Ui.text(ctx, "这个分组里没有可播放的台", 1.2f, C.dim, 400))
        }
    }

    private fun previewRow(st: Station, onClick: () -> Unit): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.u(ctx, 0.85f), 0, Ui.u(ctx, 0.85f), 0)
        Ui.attachFocus(this, 1.15f, scale = 1.015f)
        setOnClickListener { onClick() }
        val flag = Ui.FlagBox(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 2.1f), Ui.u(ctx, 1.45f))
        }
        flag.set(st.cc)
        addView(flag)
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(ctx, 0.8f) }
        }
        texts.addView(Ui.text(ctx, st.name, 1.4f, C.text, 500))
        texts.addView(Ui.text(ctx, "${st.genreZh} · ${st.langZh}", 1.14f, C.dim, 400).apply {
            setPadding(0, Ui.u(ctx, 0.16f), 0, 0)
        })
        addView(texts)
        val fav = shell.store.isFavorite(st.id, st.url)
        addView(Glyph(ctx, if (fav) Glyph.Kind.HEART_FILL else Glyph.Kind.HEART,
            if (fav) C.accent else Ui.dim(C.dim, 0.5f), 1.5f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.5f), Ui.u(ctx, 1.5f))
        })
    }

    private fun open(city: City) {
        val indices = shell.repo.cityStations(cc, city.index)
        shell.push(StationListScreen(
            shell, "stations", city.name, "${indices.size} 个电台", indices = indices
        ))
    }

    override fun onShown() {
        listRv.post {
            listRv.scrollToPosition(focusedPos)
            listRv.post {
                val holder = listRv.findViewHolderForAdapterPosition(focusedPos)
                val row = (holder?.itemView as? FrameLayout)?.getChildAt(0)
                row?.requestFocus()
            }
        }
    }

    /**
     * 左右键把左侧城市列表和右侧电台预览串起来：
     * 在左边按右 → 落到右边的第一行电台；在右边按左 → 回到当前城市。
     * 上下键仍旧交给 RecyclerView / 面板自己处理。
     */
    override fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> when {
                listRv.findFocus() != null -> focusPreviewFirst()
                // 已经在右侧预览里，右边没有去处，吞掉这次按键
                previewBox.findFocus() != null -> true
                else -> false
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (previewBox.findFocus() != null) {
                focusCityList()
                true
            } else {
                false
            }
            else -> false
        }
    }

    private fun focusPreviewFirst(): Boolean {
        val row = previewRows.firstOrNull { it.isShown } ?: return false
        row.requestFocus()
        return true
    }

    private fun focusCityList() {
        listRv.post {
            val holder = listRv.findViewHolderForAdapterPosition(focusedPos) ?: return@post
            ((holder.itemView as? FrameLayout)?.getChildAt(0))?.requestFocus()
        }
    }

    private fun fmt(n: Int) = String.format("%,d", n)

    /** 城市列表：RecyclerView + 自身焦点态。 */
    inner class CityAdapter(
        private val onFocus: (Int) -> Unit,
        private val onClick: (Int) -> Unit,
    ) : RecyclerView.Adapter<CityAdapter.H>() {

        private var items: List<City> = emptyList()

        fun submit(list: List<City>) {
            items = list
            notifyDataSetChanged()
        }

        inner class H(val wrap: FrameLayout) : RecyclerView.ViewHolder(wrap)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): H {
            val wrap = FrameLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(ctx, 5.3f)
                )
                setPadding(0, 0, 0, Ui.u(ctx, 0.7f))
            }
            return H(wrap)
        }

        override fun onBindViewHolder(holder: H, position: Int) {
            val city = items[position]
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.u(ctx, 1.1f), 0, Ui.u(ctx, 1.0f), 0)
            }
            val name = Ui.text(ctx, city.name, 1.62f, C.text, 500)
            row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.text(ctx, "${Ui.count(city.n)} 个电台", 1.24f, C.dim, 400))
            row.addView(Glyph(ctx, Glyph.Kind.CHEVRON_RIGHT, Ui.dim(C.dim, 0.6f), 1.35f).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.35f), Ui.u(ctx, 1.35f))
                    .apply { leftMargin = Ui.u(ctx, 0.7f) }
            })
            // 只在「获得焦点」时刷新右侧预览：失去焦点时也刷新会把刚拿到焦点的
            // 预览行整批销毁，结果就是按右键后焦点凭空消失。
            Ui.attachFocus(row, 1.2f, scale = 1.01f) { has ->
                if (has) onFocus(holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position)
            }
            row.setOnClickListener {
                onClick(holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position)
            }
            holder.wrap.removeAllViews()
            holder.wrap.addView(row, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        override fun getItemCount(): Int = items.size
    }
}
