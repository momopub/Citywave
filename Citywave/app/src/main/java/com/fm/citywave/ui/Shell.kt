package com.fm.citywave.ui

import android.content.Context
import android.view.KeyEvent
import android.view.View
import com.fm.citywave.data.DataRepository
import com.fm.citywave.data.Store
import com.fm.citywave.model.Station
import com.fm.citywave.player.PlayerController

interface Shell {
    val context: Context
    val repo: DataRepository
    val store: Store
    val player: PlayerController
    val overlay: Overlay
    /** 上次播放过的电台（还没开始播时首页 hero 用它）。 */
    val lastStationOrNull: Station?

    fun openRoot(tag: String)
    fun push(screen: Screen)
    fun pop(): Boolean
    fun toast(message: String)
    fun refreshChrome()
    fun showTools(station: Station? = null)

    fun requestFocusFirst(view: View)

    // ---- 播放动作：首页 hero、迷你播放条、遥控器媒体键共用同一套 ----
    fun playStation(station: Station, pool: IntArray? = null)
    fun playLast()
    fun togglePlay()
    fun stepStation(delta: Int)
    fun randomPlay()
    fun toggleFavorite(station: Station)
}

abstract class Screen(val tag: String) {
    private var content: View? = null

    fun root(): View = content ?: build().also { content = it }

    abstract fun build(): View
    open fun onShown() {}
    open fun onHidden() {}
    open fun onKey(event: KeyEvent): Boolean = false
    open fun onLongCenter(): Boolean = false
    open fun onChromeChanged() {}
}
