package com.fm.citywave

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import com.fm.citywave.data.DataRepository
import com.fm.citywave.data.Store
import com.fm.citywave.model.Station
import com.fm.citywave.player.MediaButtons
import com.fm.citywave.player.PlaybackService
import com.fm.citywave.player.PlayerController
import com.fm.citywave.player.PlayerState
import com.fm.citywave.ui.Backdrop
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.NowBar
import com.fm.citywave.ui.Overlay
import com.fm.citywave.ui.Screen
import com.fm.citywave.ui.ScreenHost
import com.fm.citywave.ui.Shell
import com.fm.citywave.ui.SignalMapView
import com.fm.citywave.ui.TopBar
import com.fm.citywave.ui.Ui
import com.fm.citywave.ui.W
import com.fm.citywave.ui.cities.CitiesScreen
import com.fm.citywave.ui.countries.CountriesScreen
import com.fm.citywave.ui.favorites.FavoritesScreen
import com.fm.citywave.ui.filters.FiltersScreen
import com.fm.citywave.ui.home.HomeScreen
import com.fm.citywave.ui.search.SearchScreen
import com.fm.citywave.ui.settings.RandomRangeScreen
import com.fm.citywave.ui.settings.SettingsScreen
import com.fm.citywave.ui.stations.StationListScreen
import com.fm.citywave.ui.tools.ToolsMenu
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.system.exitProcess

/**
 * 原生壳：渐变背景 + 顶栏（Logo/搜索/设置/时钟）+ 页面栈 + 底部迷你播放条。
 *
 * 尺寸体系：1u = 屏幕宽度的 1%。为了 1080p / 4K 不用各写一套，
 * 把 densityDpi 校正成屏宽/8，Ui.u() 里的 12.8dp 就恰好等于 1% 屏宽。
 */
class MainActivity : Activity(), Shell {

    private companion object {
        const val PAD_H_U = 3.6f
        const val PAD_V_U = 1.9f
        const val TOP_U = 6.4f
        const val NOW_U = 6.8f
        /** 首页再按一次返回键的窗口。 */
        const val EXIT_MS = 2_000L
        /** 「全部记录」只展示最近这么多条。 */
        const val RECENTS_MAX = 20
        /** 屏保倒计时的检查间隔：只比一次时间和设置，开销可以忽略。 */
        const val IDLE_TICK_MS = 5_000L
        const val TAG = "CitywaveKey"
    }

    override val context: Context get() = this
    override lateinit var repo: DataRepository
    override lateinit var store: Store
    override lateinit var player: PlayerController
    override lateinit var overlay: Overlay

    private lateinit var rootBox: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var host: ScreenHost
    private lateinit var topBar: TopBar
    private lateinit var nowBar: NowBar
    private lateinit var tools: ToolsMenu
    private lateinit var signalMap: SignalMapView

    private var hint = ""
    private var uiReady = false
    private var longPressed = false
    private var backArmed = false

    private val main = Handler(Looper.getMainLooper())
    private val longPress = Runnable {
        longPressed = true
        toolsForFocus()
    }
    private val disarmBack = Runnable { backArmed = false }
    private var saver: com.fm.citywave.ui.ScreensaverView? = null
    private var preSaverFocus: View? = null
    /** 最后一次「真按键」的时间，屏保倒计时用它算，跟界面刷新无关。 */
    private var lastInputAt = 0L
    private val idle = object : Runnable {
        override fun run() {
            if (enterScreensaverIfIdle()) return
            main.postDelayed(this, IDLE_TICK_MS)
        }
    }
    private val volumeObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            if (::nowBar.isInitialized) nowBar.updateVolume()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val dm = newBase.resources.displayMetrics
        val widthPx = max(dm.widthPixels, dm.heightPixels)
        val conf = Configuration(newBase.resources.configuration)
        if (widthPx > 0) conf.densityDpi = (widthPx / 8f).roundToInt()
        super.attachBaseContext(newBase.createConfigurationContext(conf))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        hideSystemUi()

        store = Store(this)
        showSplash()

        Thread({
            // 搜索索引 3 万多条，第一次建要几百毫秒；在这里建好，进搜索页就不会卡。
            val loaded = runCatching {
                DataRepository(applicationContext).also { it.warmSearch() }
            }
            main.post {
                val data = loaded.getOrNull()
                if (data == null) {
                    showSplash("数据读取失败，请重试", retry = true)
                } else {
                    repo = data
                    buildUi()
                }
            }
        }, "citywave-data").start()
    }

    // -------------------------------------------------------------- 启动画面

    private fun showSplash(message: String = "正在载入电台索引…", retry: Boolean = false) {
        val box = FrameLayout(this)
        box.addView(Backdrop(this), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        col.addView(com.fm.citywave.ui.LogoMark(this), LinearLayout.LayoutParams(
            u(5.2f), u(5.2f)
        ))
        col.addView(Ui.text(this, "Citywave", 3.0f, C.text, 700).apply {
            setPadding(0, u(0.9f), 0, 0)
        })
        col.addView(Ui.text(this, message, 1.4f, C.dim, 400).apply {
            setPadding(0, u(1.6f), 0, 0)
        })
        if (retry) {
            val button = Ui.text(this, "重新载入", 1.4f, C.onAccent, 500).apply {
                background = Ui.card(this@MainActivity, C.accent, 99f)
                gravity = Gravity.CENTER
                setPadding(u(2.4f), u(0.7f), u(2.4f), u(0.7f))
                isFocusable = true
                isFocusableInTouchMode = true
                setOnClickListener { recreate() }
            }
            col.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = u(2f) })
        }
        box.addView(col, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })
        setContentView(box)
        if (retry) col.post { col.getChildAt(col.childCount - 1)?.requestFocus() }
    }

    // -------------------------------------------------------------- 主界面

    private fun buildUi() {
        player = PlayerController(this, repo).also {
            it.onState = { refreshChrome() }
            it.onStation = { refreshChrome() }
            it.onHint = { msg -> hint = msg; refreshChrome() }
        }
        tools = ToolsMenu(this)

        rootBox = FrameLayout(this)
        rootBox.addView(Backdrop(this), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        // 首页右侧的全球电台信号地图：只做氛围，不接收焦点
        signalMap = SignalMapView(this).apply {
            isFocusable = false
            isClickable = false
            visibility = View.GONE
        }
        rootBox.addView(signalMap, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(u(PAD_H_U), u(PAD_V_U), u(PAD_H_U), u(PAD_V_U))
        }

        topBar = TopBar(
            this,
            onHome = { openRoot("home") },
            onSearch = { openRoot("search") },
            onSettings = { openRoot("settings") },
            onBack = { handleBack() },
        )
        content.addView(topBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, u(TOP_U)
        ))

        host = ScreenHost(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = u(0.5f) }
        }
        content.addView(host)

        nowBar = NowBar(
            this,
            onPlay = { togglePlay() },
            onPrev = { stepStation(-1) },
            onNext = { stepStation(1) },
            onFav = { toggleFavoriteCurrent() },
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, u(NOW_U)
            ).apply { topMargin = u(1.1f) }
        }
        content.addView(nowBar)
        rootBox.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        overlay = Overlay(rootBox, content)
        setContentView(rootBox)
        openRoot("home")
        // 媒体键若被系统直接发给 MediaSession，也从这里回到同一套逻辑
        MediaButtons.onNext = { stepStation(1) }
        MediaButtons.onPrev = { stepStation(-1) }
        MediaButtons.onPlayPause = { togglePlay() }
        player.connect()
        uiReady = true
        resetIdle()
        askNotificationPermission()
    }

    // -------------------------------------------------------------- Shell

    override fun openRoot(tag: String) {
        val screen: Screen = when (tag) {
            "countries" -> CountriesScreen(this)
            "cities" -> CitiesScreen(this, store.lastCountry)
            "favorites" -> FavoritesScreen(this)
            "recents" -> StationListScreen(
                this, "recents", "最近听过", "最近播放的 20 条记录",
                saved = store.recents().take(RECENTS_MAX).map { repo.saved(it) },
                empty = "还没有收听记录",
            )
            "filters" -> FiltersScreen(this)
            "randomRange" -> RandomRangeScreen(this)
            "settings" -> SettingsScreen(this)
            "search" -> SearchScreen(this)
            else -> HomeScreen(this)
        }
        hint = ""
        host.openRoot(screen)
        refreshChrome()
    }

    override fun push(screen: Screen) {
        host.push(screen)
        refreshChrome()
    }

    override fun pop(): Boolean {
        val popped = host.pop()
        if (popped) refreshChrome()
        return popped
    }

    override fun toast(message: String) {
        if (message.isNotEmpty()) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun refreshChrome() {
        if (!::nowBar.isInitialized) return
        val st = player.current
        val fav = st != null && store.isFavorite(st.id, st.url)
        nowBar.update(st, player.state, fav, hint)
        val tag = host.current?.tag
        val onHome = tag == null || tag == "home"
        nowBar.visibility = if (onHome) View.GONE else View.VISIBLE
        topBar.setSection(if (onHome) null else sectionTitle(tag!!))
        syncSignalMap(onHome)
        host.current?.onChromeChanged()
    }

    /** 信号地图只在首页出现；播放时发射电波，暂停/未播时静止。 */
    private fun syncSignalMap(onHome: Boolean) {
        val st = player.current ?: lastStationOrNull
        // 没有电台时也铺底图：右侧不至于空着，只是没有橙色信号点
        signalMap.visibility = if (onHome) View.VISIBLE else View.GONE
        if (!onHome) {
            signalMap.setPlaying(false)
            return
        }
        signalMap.setStation(st?.cc)
        val state = player.state
        signalMap.setPlaying(
            st != null && player.current != null &&
                (state == PlayerState.LIVE || state == PlayerState.CONNECTING)
        )
    }

    private fun sectionTitle(tag: String): String = when {
        tag == "countries" -> "国家与地区"
        tag == "favorites" -> "我的收藏"
        tag == "filters" -> "筛选"
        tag == "randomRange" -> "随机听范围"
        tag == "settings" -> "设置"
        tag == "search" -> "搜索"
        tag == "cities" -> store.lastCountry.let { repo.country(it)?.zh ?: "城市" }
        tag == "stations" -> "电台列表"
        tag == "recents" -> "最近听过"
        else -> ""
    }

    override fun showTools(station: Station?) {
        tools.show(station)
    }

    override fun requestFocusFirst(view: View) {
        view.requestFocus()
    }

    // -------------------------------------------------------------- 播放动作

    override fun playStation(station: Station, pool: IntArray?) {
        hint = ""
        player.play(station, pool)
        val saved = repo.toSaved(station)
        store.lastStation = saved
        store.pushRecent(saved)
        refreshChrome()
    }

    override fun playLast() {
        val last = store.lastStation ?: run {
            randomPlay()
            return
        }
        val pool = store.recents().map { repo.saved(it) }
        hint = ""
        player.play(repo.saved(last), saved = pool)
        refreshChrome()
    }

    override val lastStationOrNull: Station?
        get() = store.lastStation?.let { saved -> runCatching { repo.saved(saved) }.getOrNull() }

    override fun togglePlay() {
        if (player.current == null) {
            playLast()
            return
        }
        hint = ""
        player.toggle()
        refreshChrome()
    }

    override fun stepStation(delta: Int) {
        if (player.current == null) {
            randomPlay()
            return
        }
        hint = ""
        if (delta > 0) player.next() else player.prev()
        refreshChrome()
    }

    override fun randomPlay() {
        val f = randomScope()
        val station = repo.random(f)
        if (station == null) {
            toast(
                if (store.randomCountries.isEmpty()) "这个范围里没有电台"
                else "选中的国家里没有电台，去设置放宽范围"
            )
            return
        }
        playStation(station, repo.filtered(f))
    }

    /**
     * 随机听的实际范围 = 筛选面板的条件 + 设置里的「随机听范围」国家。
     * 两个国家条件都存在时取交集，避免出现「设置里选了 3 国却随机到别处」。
     */
    private fun randomScope(): com.fm.citywave.model.Filters {
        val base = store.filters
        val ccs = store.randomCountries
        if (ccs.isEmpty()) return base
        val picked = ccs.mapNotNull { repo.countryIndex(it).takeIf { i -> i >= 0 } }.toSet()
        if (picked.isEmpty()) return base
        val merged = if (base.countries.isEmpty()) picked else base.countries.intersect(picked)
        return base.copy(countries = merged)
    }

    override fun toggleFavorite(station: Station) {
        val on = store.toggleFavorite(repo.toSaved(station))
        toast(if (on) "已收藏「${station.name}」" else "已取消收藏")
        refreshChrome()
    }

    private fun toggleFavoriteCurrent() {
        val st = player.current ?: lastStationOrNull ?: run {
            toast("还没有可以收藏的电台")
            return
        }
        toggleFavorite(st)
    }

    // -------------------------------------------------------------- 按键

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!uiReady) return super.dispatchKeyEvent(event)
        // 屏保期间任何按键都只用来退出，不要再触发后面的播放 / 返回
        if (saver != null) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                dismissScreensaver()
                resetIdle()
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) resetIdle()
        val down = event.action == KeyEvent.ACTION_DOWN

        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (down && event.repeatCount == 0) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (down && event.repeatCount == 0) {
                    if (player.current == null) playLast() else player.resumeIfPaused()
                    refreshChrome()
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (down && event.repeatCount == 0) player.pauseIfPlaying()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> {
                if (down && event.repeatCount == 0) stepStation(1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> {
                if (down && event.repeatCount == 0) stepStation(-1)
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> {
                if (down) toolsForFocus()
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (down) handleBack()
                return true
            }
        }

        // 覆盖层打开时，方向/确定全交给面板自己处理，避免焦点跑到背后的页面。
        if (overlay.isShowing) return super.dispatchKeyEvent(event)

        // 在顶栏按向下：直接进当前页面的第一个可聚焦项，别让默认几何搜索挑到底部播放条。
        if (down && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
            inside(topBar, currentFocus)
        ) {
            val target = host.current?.let { firstFocusable(it.root()) }
            if (target != null && target.requestFocus()) return true
        }

        val isCenter = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            event.keyCode == KeyEvent.KEYCODE_ENTER
        if (isCenter) {
            if (!down) {
                main.removeCallbacks(longPress)
                if (longPressed) {
                    // 长按已经弹了工具菜单，吞掉这次抬起，避免同时触发点击。
                    longPressed = false
                    currentFocus?.isPressed = false
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
            if (event.isLongPress) {
                longPressed = true
                toolsForFocus()
                return true
            }
            if (event.repeatCount > 0) return true
            val focused = currentFocus
            if (focused == null || !focused.isClickable) {
                // 焦点落在空白处：确认键当作播放/暂停
                togglePlay()
                return true
            }
            longPressed = false
            main.removeCallbacks(longPress)
            main.postDelayed(longPress, 560)
        }

        if (down) {
            val screen = host.current
            if (screen != null && inside(screen.root(), currentFocus) && screen.onKey(event)) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun firstFocusable(view: View): View? {
        if (view.visibility != View.VISIBLE || !view.isShown) return null
        if (view.isFocusable) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = firstFocusable(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val handled = super.onKeyDown(keyCode, event)
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            if (::nowBar.isInitialized) main.postDelayed({ nowBar.updateVolume() }, 120)
        }
        return handled
    }

    private fun toolsForFocus() {
        val screen = host.current
        val focused = currentFocus
        if (screen != null && inside(screen.root(), focused) && screen.onLongCenter()) return
        tools.show(player.current)
    }

    private fun handleBack(): Boolean {
        if (overlay.isShowing) {
            overlay.close()
            return true
        }
        if (host.pop()) {
            refreshChrome()
            return true
        }
        if (host.current?.tag == "home") {
            // 首页按返回：先提示一次，2 秒内再按才真的退
            if (backArmed) {
                quitApp()
                return true
            }
            backArmed = true
            main.removeCallbacks(disarmBack)
            main.postDelayed(disarmBack, EXIT_MS)
            toast("再按一次返回键退出")
            return true
        }
        // 其它根页面按返回回首页，不退出
        openRoot("home")
        return true
    }

    /** 退出：停掉播放服务与通知，然后连进程一起收掉。 */
    private fun quitApp() {
        main.removeCallbacksAndMessages(null)
        MediaButtons.clear()
        runCatching { overlay.close() }
        runCatching { stopService(Intent(this, PlaybackService::class.java)) }
        runCatching { if (::player.isInitialized) player.release() }
        runCatching { finishAndRemoveTask() }
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { Process.killProcess(Process.myPid()) }
            runCatching { exitProcess(0) }
        }, 400)
    }

    // -------------------------------------------------------------- 屏保

    /**
     * 记一次「用户真的按了键」。倒计时只认这个，界面刷新（播放状态、列表刷新）不算，
     * 否则电台一直在缓冲/切状态，屏保永远等不到。
     */
    private fun resetIdle() {
        lastInputAt = android.os.SystemClock.elapsedRealtime()
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_TICK_MS)
    }

    /** 到点就起屏保，返回 true 表示已经进屏保，ticker 不用再排。 */
    private fun enterScreensaverIfIdle(): Boolean {
        if (saver != null) return true
        if (isFinishing || !hasWindowFocus()) return false
        // 弹层开着的时候先不进屏保，免得一屏盖住用户正在看的窗口
        if (overlay.isShowing) return false
        val minutes = runCatching { store.screensaverMinutes }.getOrDefault(10)
        if (minutes <= 0) return false
        val idleMs = android.os.SystemClock.elapsedRealtime() - lastInputAt
        if (idleMs < minutes * 60_000L) return false
        showScreensaver()
        return true
    }

    private fun showScreensaver() {
        if (saver != null || !::rootBox.isInitialized) return
        val view = com.fm.citywave.ui.ScreensaverView(this)
        val st = player.current ?: lastStationOrNull
        view.bind(st?.name)
        preSaverFocus = currentFocus
        rootBox.addView(view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        saver = view
        hideSystemUi()
    }

    private fun dismissScreensaver() {
        val view = saver ?: return
        saver = null
        (view.parent as? ViewGroup)?.removeView(view)
        val back = preSaverFocus
        preSaverFocus = null
        if (back != null && back.isAttachedToWindow && back.isShown) back.requestFocus()
        hideSystemUi()
    }

    /** 焦点是否在某个视图树里。 */
    private fun inside(ancestor: View?, child: View?): Boolean {
        if (ancestor == null || child == null) return false
        var p: View? = child
        while (p != null) {
            if (p === ancestor) return true
            p = p.parent as? View
        }
        return false
    }

    // -------------------------------------------------------------- 生命周期

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        if (::nowBar.isInitialized) main.postDelayed({ nowBar.updateVolume() }, 60)
        if (::topBar.isInitialized) topBar.tickClock()
        resetIdle()
    }

    override fun onPause() {
        main.removeCallbacks(idle)
        runCatching { contentResolver.unregisterContentObserver(volumeObserver) }
        super.onPause()
    }

    override fun onDestroy() {
        MediaButtons.clear()
        if (::overlay.isInitialized) overlay.close()
        if (uiReady) player.release()
        main.removeCallbacks(longPress)
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        val perm = android.Manifest.permission.POST_NOTIFICATIONS
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return
        runCatching { requestPermissions(arrayOf(perm), 1) }
    }

    private fun u(value: Float): Int = Ui.u(this, value)
}
