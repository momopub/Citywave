package com.fm.citywave.ui.search

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.Filters
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W
import com.fm.citywave.ui.stations.StationAdapter
import com.fm.citywave.ui.stations.StationRow

/**
 * 搜索：一个输入框 + 结果列表，右上角可以进筛选页。
 * 索引在数据加载线程里预热过，这里只是扫字符串。
 */
class SearchScreen(private val shell: Shell) : Screen("search") {

    private val ctx = shell.context
    private val main = Handler(Looper.getMainLooper())
    private lateinit var field: EditText
    private lateinit var rv: RecyclerView
    private lateinit var adapter: StationAdapter
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var emptyBox: LinearLayout
    private lateinit var emptyTitle: TextView
    private lateinit var emptyHint: TextView

    private var indices: IntArray = IntArray(0)
    private var focusedPos = 0
    private var query = ""
    private var pending: Runnable? = null

    override fun build(): View {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
        }

        val (head, right) = W.pageHeader(ctx, "搜索", "输入台名就能找到，索引覆盖全部电台")
        title = (head.getChildAt(0) as LinearLayout).getChildAt(0) as TextView
        subtitle = (head.getChildAt(0) as LinearLayout).getChildAt(1) as TextView
        right.addView(W.smallPill(ctx, "筛选") { shell.push(com.fm.citywave.ui.filters.FiltersScreen(shell)) })
        root.addView(head, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.u(ctx, 1.0f) })

        // 搜索框
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glass(ctx, 99f, topAlpha = 0x22, bottomAlpha = 0x14)
            setPadding(Ui.u(ctx, 1.5f), 0, Ui.u(ctx, 1.5f), 0)
        }
        box.addView(Glyph(ctx, Glyph.Kind.SEARCH, C.dim, 1.9f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 1.9f), Ui.u(ctx, 1.9f))
        })
        field = EditText(ctx).apply {
            hint = "搜索电台名称"
            setHintTextColor(Ui.dim(C.dim, 0.75f))
            setTextColor(C.text)
            typeface = Ui.face(ctx, 400)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.u(ctx, 1.75f).toFloat())
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(Ui.u(ctx, 0.9f), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { showKeyboard() }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard()
                    if (indices.isNotEmpty()) play(0)
                    true
                } else false
            }
        }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                scheduleSearch(s?.toString().orEmpty())
            }
        })
        box.addView(field)
        if (field.hasFocus()) showKeyboard()
        field.setOnFocusChangeListener { _, has ->
            box.background = Ui.glass(
                ctx, 99f,
                topAlpha = if (has) 0x30 else 0x22,
                bottomAlpha = if (has) 0x1C else 0x14,
                border = true, borderAlpha = if (has) 0x55 else 0x24
            )
            if (has) showKeyboard() else hideKeyboard()
        }
        root.addView(box, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.u(ctx, 5.4f)
        ).apply { bottomMargin = Ui.u(ctx, 1.0f) })

        val body = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        }
        adapter = StationAdapter(
            ctx, 0,
            { pos -> shell.repo.station(indices[pos]) },
            { shell.store.isFavorite(it.id, it.url) },
            { pos, _ -> play(pos) },
            { pos -> focusedPos = pos },
        )
        rv = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = this@SearchScreen.adapter
            itemAnimator = null
            setHasFixedSize(true)
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            clipToPadding = false
        }
        body.addView(rv, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        emptyBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        emptyBox.addView(Glyph(ctx, Glyph.Kind.SEARCH, Ui.dim(C.dim, 0.45f), 4.8f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(ctx, 4.8f), Ui.u(ctx, 4.8f))
        })
        emptyTitle = Ui.text(ctx, "热门电台", 1.9f, C.text, 600).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.u(ctx, 1.0f), 0, 0)
        }
        emptyHint = Ui.text(ctx, "按确定打开键盘输入台名", 1.34f, C.dim, 400).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.u(ctx, 0.6f), 0, 0)
        }
        emptyBox.addView(emptyTitle)
        emptyBox.addView(emptyHint)
        body.addView(emptyBox, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })
        root.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        showDefault()
        return root
    }

    /** 没输入时先给一张热门榜，用户一进来就有东西可点。 */
    private fun showDefault() {
        indices = shell.repo.filtered(Filters()).take(60).toIntArray()
        adapter.count = indices.size
        adapter.notifyDataSetChanged()
        subtitle.text = "输入台名就能找到，索引覆盖全部电台"
        emptyBox.visibility = View.GONE
        rv.visibility = View.VISIBLE
    }

    private fun scheduleSearch(text: String) {
        pending?.let { main.removeCallbacks(it) }
        val task = Runnable { runSearch(text) }
        pending = task
        main.postDelayed(task, 200L)
    }

    private fun runSearch(text: String) {
        query = text.trim()
        if (query.isEmpty()) {
            showDefault()
            return
        }
        // 索引可能第一次才建（正常在启动线程里建好了），放到后台线程别卡界面
        Thread({
            val hits = shell.repo.search(query)
            main.post {
                if (query != text.trim()) return@post
                indices = hits
                adapter.count = hits.size
                adapter.notifyDataSetChanged()
                focusedPos = 0
                subtitle.text = if (hits.isEmpty()) "没有找到「$query」" else "找到 ${hits.size} 个电台"
                emptyBox.visibility = if (hits.isEmpty()) View.VISIBLE else View.GONE
                rv.visibility = if (hits.isEmpty()) View.INVISIBLE else View.VISIBLE
                if (hits.isEmpty()) {
                    emptyTitle.text = "没有找到「$query」"
                    emptyHint.text = "试试更短的词，或者用筛选页按国家/语言找"
                }
            }
        }, "rd-search").start()
    }

    private fun play(pos: Int) {
        if (pos !in indices.indices) return
        val st = shell.repo.station(indices[pos])
        shell.playStation(st, indices)
        rv.post {
            val holder = rv.findViewHolderForAdapterPosition(pos)
            ((holder?.itemView as? FrameLayout)?.getChildAt(0) as? StationRow)?.requestFocus()
        }
    }

    private fun showKeyboard() {
        field.postDelayed({
            field.requestFocus()
            val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }, 120L)
    }

    private fun hideKeyboard() {
        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(field.windowToken, 0)
    }

    override fun onShown() {
        field.post { field.requestFocus() }
    }

    override fun onHidden() {
        hideKeyboard()
    }

    /**
     * 输入框里的左右键不要走光标（遥控器很难用），直接交给焦点系统：
     * 左出输入框、下到结果列表。确定键拉起键盘。
     */
    override fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val focused = rv.findFocus()
        if (focused is StationRow) {
            return event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        }
        if (field.hasFocus()) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> true
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    hideKeyboard()
                    val holder = rv.findViewHolderForAdapterPosition(0)
                    ((holder?.itemView as? FrameLayout)?.getChildAt(0)
                        ?: findFirstRow())?.requestFocus() ?: false
                    true
                }
                else -> false
            }
        }
        return false
    }

    private fun findFirstRow(): View? {
        for (i in 0 until rv.childCount) {
            val row = (rv.getChildAt(i) as? FrameLayout)?.getChildAt(0)
            if (row != null && row.isShown) return row
        }
        return null
    }

    override fun onLongCenter(): Boolean {
        if (indices.isEmpty()) return false
        shell.showTools(shell.repo.station(indices[focusedPos.coerceIn(0, indices.size - 1)]))
        return true
    }
}
