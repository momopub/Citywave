package com.fm.citywave.ui.filters

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.fm.citywave.model.Filters
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.stations.StationListScreen

/**
 * 四列筛选：类型 / 语言 / 国家 / 城市。
 *
 * 方向键口径：上/下只在同一列里走（顶行向上吞掉、列尾向下到页脚），
 * 左/右只在列之间横移（最左列按左交回左侧导航栏，最右列按右吞掉）。
 */
class FiltersScreen(private val shell: Shell) : Screen("filters") {

    private val ctx = shell.context

    private val genres: MutableSet<Int> = shell.store.filters.genres.toMutableSet()
    private val langs: MutableSet<Int> = shell.store.filters.langs.toMutableSet()
    private val countries: MutableSet<Int> = shell.store.filters.countries.toMutableSet()
    private val cities: MutableSet<String> = shell.store.filters.cities.toMutableSet()
    private var hls: Boolean = shell.store.filters.hlsOnly

    private val rows = LinkedHashMap<String, OptionRow>()
    private val boxes = ArrayList<LinearLayout>()
    private val cityBox: LinearLayout get() = boxes[3]

    private lateinit var pickedChip: TextView
    private lateinit var hlsChip: TextView
    private lateinit var summary: TextView
    private lateinit var countText: TextView
    private lateinit var rootView: View
    private var applyBtn: View? = null
    /** 页脚「应用并返回」的 id；列尾需要显式指向它，否则 DOWN 会被 ScrollView 吃掉。 */
    private val applyId = View.generateViewId()

    private fun filters() = Filters(
        genres.toSet(), langs.toSet(), countries.toSet(), cities.toSet(), hls
    )

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }
        val (head, headRight) = com.fm.citywave.ui.W.pageHeader(
            ctx, "筛选", "作用于随机听、上一首/下一首和国家 / 城市 / 电台列表"
        )
        hlsChip = com.fm.citywave.ui.W.smallPill(ctx, "只看 HLS 流") {
            hls = !hls
            refresh()
        }
        headRight.addView(hlsChip)
        pickedChip = Ui.text(ctx, "0 项已选", 1.3f, C.accent, 500).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 1.2f), 0, 0, Ui.u(ctx, 0.5f))
        }
        headRight.addView(pickedChip)
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.0f) })

        val cols = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        listOf("类型", "语言", "国家", "城市").forEachIndexed { i, title ->
            val panel = column(title)
            cols.addView(panel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                if (i > 0) leftMargin = Ui.u(ctx, 0.8f)
            })
        }
        root.addView(cols)

        val foot = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glass(ctx, 1.5f)
            setPadding(Ui.u(ctx, 1.4f), Ui.u(ctx, 0.9f), Ui.u(ctx, 1.4f), Ui.u(ctx, 0.9f))
        }
        val info = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        summary = Ui.text(ctx, "", 1.3f, C.dim, 400)
        countText = Ui.text(ctx, "", 1.55f, C.text, 500)
        info.addView(summary)
        info.addView(countText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.u(ctx, 0.25f) })
        foot.addView(info)

        val reset = pill("重置", false) { reset() }
        val apply = pill("应用并返回", true) { apply() }
        apply.id = applyId
        applyBtn = apply
        foot.addView(reset, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 3.9f)
        ))
        foot.addView(apply, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, Ui.u(ctx, 3.9f)
        ).apply { leftMargin = Ui.u(ctx, 0.9f) })
        root.addView(foot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.u(ctx, 0.9f) })

        rootView = root
        fillColumns()
        refresh()
        return root
    }

    // ---------------------------------------------------------------- 列

    private fun column(title: String): LinearLayout {
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, 1.5f)
            setPadding(Ui.u(ctx, 0.8f), Ui.u(ctx, 0.9f), Ui.u(ctx, 0.8f), Ui.u(ctx, 0.8f))
        }
        panel.addView(Ui.text(ctx, title, 1.4f, C.dim, 500).apply {
            setPadding(Ui.u(ctx, 0.3f), 0, 0, Ui.u(ctx, 0.55f))
        })
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
        }
        scroll.addView(box, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        panel.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        boxes += box
        return panel
    }

    private fun addOption(box: LinearLayout, opt: Opt) {
        val row = OptionRow(ctx).apply {
            bind(opt.label, opt.count, opt.checked)
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener {
                opt.toggle()
                refresh()
            }
        }
        rows[opt.key] = row
        box.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 3.95f)
        ).apply { bottomMargin = Ui.u(ctx, 0.62f) })
    }

    private class Opt(
        val key: String,
        val label: String,
        val count: Int,
        val checked: Boolean,
        val toggle: () -> Unit,
    )

    private fun fillColumns() {
        shell.repo.genres.forEachIndexed { i, g ->
            addOption(boxes[0], Opt("g$i", g.zh, g.n, i in genres) {
                if (!genres.add(i)) genres.remove(i)
            })
        }
        shell.repo.langs.forEachIndexed { i, l ->
            addOption(boxes[1], Opt("l$i", l.zh, l.n, i in langs) {
                if (!langs.add(i)) langs.remove(i)
            })
        }
        // 国家按电台数从多到少，中国固定第一
        val countries = shell.repo.countries.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<com.fm.citywave.model.Country>> { it.value.n }
                    .thenBy { it.value.zh }
            )
        countries.forEach { (i, c) ->
            addOption(boxes[2], Opt("c$i", c.zh, c.n, i in this.countries) {
                if (!this.countries.add(i)) this.countries.remove(i)
                // 城市列跟着选中的国家走
                fillCities()
            })
        }
        fillCities()
        boxes.forEach { box ->
            box.getChildAt(box.childCount - 1)?.nextFocusDownId = applyId
        }
    }

    /** 城市列跟着选中的国家走；换国家selection时重建这一列（焦点不会在这里）。 */
    private fun fillCities() {
        val box = cityBox
        box.removeAllViews()
        rows.keys.filter { it.startsWith("t") }.forEach { rows.remove(it) }
        val options = shell.repo.cityOptions(countries.toSet(), CITY_LIMIT)
        options.forEach { city ->
            val label = if (countries.isEmpty()) "${city.name} · ${city.countryZh}" else city.name
            addOption(box, Opt("t${city.key}", label, city.n, city.key in cities) {
                if (!cities.add(city.key)) cities.remove(city.key)
            })
        }
        box.getChildAt(box.childCount - 1)?.nextFocusDownId = applyId
    }

    private fun pill(label: String, accent: Boolean, action: () -> Unit): TextView =
        Ui.text(ctx, label, 1.4f, if (accent) C.onAccent else C.text, 500).apply {
            val normal = if (accent) {
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
                    0xFFFF7C5A.toInt(), 0xFFF0512F.toInt()
                )).apply { cornerRadius = Ui.u(ctx, 99f).toFloat() }
            } else {
                Ui.glass(ctx, 99f, topAlpha = 0x1F, bottomAlpha = 0x11)
            }
            val hot = if (accent) {
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
                    0xFFFF9375.toInt(), 0xFFFF5A34.toInt()
                )).apply { cornerRadius = Ui.u(ctx, 99f).toFloat() }
            } else {
                Ui.glass(ctx, 99f, topAlpha = 0x3A, bottomAlpha = 0x22, borderAlpha = 0x55)
            }
            background = normal
            gravity = Gravity.CENTER
            setPadding(Ui.u(ctx, 1.9f), 0, Ui.u(ctx, 1.9f), 0)
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { action() }
            setOnFocusChangeListener { v, has ->
                v.background = if (has) hot else normal
                v.animate().scaleX(if (has) 1.04f else 1f).scaleY(if (has) 1.04f else 1f)
                    .setDuration(120L).start()
            }
        }

    // ---------------------------------------------------------------- 按键

    override fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val focused = rootView.findFocus() ?: return false
        val col = boxes.indexOfFirst { it.indexOfChild(focused) >= 0 }
        if (col < 0) return false
        val box = boxes[col]
        val row = box.indexOfChild(focused)
        val last = box.childCount - 1
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (row < last) box.getChildAt(row + 1).requestFocus()
                else applyBtn?.requestFocus() ?: true
            }
            // 顶行再按上：先去页头的「只看 HLS」，它也是页头唯一可聚焦项
            KeyEvent.KEYCODE_DPAD_UP -> if (row > 0) box.getChildAt(row - 1).requestFocus()
            else hlsChip.requestFocus()
            KeyEvent.KEYCODE_DPAD_RIGHT ->
                if (col < boxes.size - 1) focusAt(col + 1, row) else true
            // 最左列按左交回系统，让焦点回左侧导航栏
            KeyEvent.KEYCODE_DPAD_LEFT -> if (col > 0) focusAt(col - 1, row) else true
            else -> false
        }
    }

    private fun focusAt(col: Int, row: Int): Boolean {
        val box = boxes[col]
        if (box.childCount == 0) return true
        return box.getChildAt(row.coerceIn(0, box.childCount - 1)).requestFocus()
    }

    // ---------------------------------------------------------------- 状态

    private fun selectedLabels(): String {
        val parts = ArrayList<String>()
        parts += if (genres.isEmpty()) "类型·全部"
        else "类型·" + genres.mapNotNull { shell.repo.genres.getOrNull(it)?.zh }.joinToString("/")
        parts += if (langs.isEmpty()) "语言·全部"
        else "语言·" + langs.mapNotNull { shell.repo.langs.getOrNull(it)?.zh }.joinToString("/")
        parts += if (countries.isEmpty()) "国家·全部"
        else "国家·" + countries.mapNotNull { shell.repo.countries.getOrNull(it)?.zh }.joinToString("/")
        parts += "城市·" + if (cities.isEmpty()) "全部" else "${cities.size} 个"
        if (hls) parts += "只看 HLS"
        return parts.joinToString("   ")
    }

    private fun refresh() {
        val f = filters()
        rows.forEach { (key, row) ->
            val on = when {
                key.startsWith("g") -> key.substring(1).toInt() in genres
                key.startsWith("l") -> key.substring(1).toInt() in langs
                key.startsWith("c") -> key.substring(1).toInt() in countries
                key.startsWith("t") -> key.substring(1) in cities
                else -> false
            }
            row.setChecked(on)
        }
        hlsChip.text = if (hls) "只看 HLS 流 · 开" else "只看 HLS 流"
        pickedChip.text = "${f.activeCount} 项已选"
        summary.text = selectedLabels()
        countText.text = "符合条件 ${fmt(shell.repo.count(f))} 个电台"
    }

    private fun reset() {
        genres.clear()
        langs.clear()
        countries.clear()
        cities.clear()
        hls = false
        fillCities()
        refresh()
    }

    private fun apply() {
        val f = filters()
        shell.store.filters = f
        val list = shell.repo.filtered(f)
        val screen = StationListScreen(
            shell, "stations", "筛选结果",
            "符合条件 ${fmt(list.size)} 个电台",
            indices = list,
            empty = "没有符合条件的电台，回筛选页放宽条件",
            chips = listOf("全部类型", "全部语言", "排序 · 热度"),
        )
        shell.pop()
        shell.push(screen)
    }

    override fun onShown() {
        boxes.firstOrNull()?.getChildAt(0)?.requestFocus()
    }

    private fun fmt(n: Int) = String.format("%,d", n)

    private companion object {
        /** 城市列最多放这么多项，避免一列堆上千个。 */
        const val CITY_LIMIT = 60
    }
}

private class OptionRow(context: Context) : LinearLayout(context) {

    private val box = FrameLayout(context)
    private val label = Ui.text(context, "", 1.4f, C.text, 500)
    private val count = Ui.text(context, "", 1.18f, C.dim, 400)
    private var checked = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.u(context, 0.9f), 0, Ui.u(context, 0.9f), 0)
        box.layoutParams = LayoutParams(Ui.u(context, 1.75f), Ui.u(context, 1.75f))
        addView(box)
        addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = Ui.u(context, 0.85f)
            rightMargin = Ui.u(context, 0.7f)
        })
        addView(count)
        setChecked(false)
        isFocusable = true
        isFocusableInTouchMode = true
        applyBackground(false)
        setOnFocusChangeListener { v, has ->
            applyBackground(has)
            v.animate().scaleX(if (has) 1.012f else 1f).scaleY(if (has) 1.012f else 1f)
                .setDuration(120L).start()
        }
    }

    fun bind(text: String, n: Int, checked: Boolean) {
        label.text = text
        count.text = String.format("%,d", n)
        setChecked(checked)
    }

    fun setChecked(on: Boolean) {
        checked = on
        box.background = GradientDrawable().apply {
            cornerRadius = Ui.u(context, 0.38f).toFloat()
            setColor(if (on) C.accent else C.panel2)
            setStroke(Ui.px(context, 1f).coerceAtLeast(1), if (on) C.accent else C.line)
        }
        box.removeAllViews()
        if (on) {
            box.addView(Glyph(context, Glyph.Kind.CHECK, C.onAccent, 1.15f).apply {
                layoutParams = FrameLayout.LayoutParams(Ui.u(context, 1.15f), Ui.u(context, 1.15f)).apply {
                    gravity = Gravity.CENTER
                }
            })
        }
        label.setTextColor(if (on) C.text else C.dim)
        applyBackground(isFocused)
    }

    private fun applyBackground(focused: Boolean) {
        background = if (checked) {
            Ui.glass(
                context, 1.1f,
                tint = C.accent,
                tintTop = if (focused) 0x4A else 0x2A,
                tintBottom = if (focused) 0x26 else 0x14,
                borderAlpha = if (focused) 0x77 else 0x44,
            )
        } else {
            Ui.glass(
                context, 1.1f,
                topAlpha = if (focused) 0x33 else 0x12,
                bottomAlpha = if (focused) 0x1C else 0x0A,
                borderAlpha = if (focused) 0x55 else 0x1A,
            )
        }
    }
}
