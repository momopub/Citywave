package com.fm.citywave.player

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.fm.citywave.data.DataRepository
import com.fm.citywave.model.Station
import com.google.common.util.concurrent.MoreExecutors

/**
 * UI 侧只跟 MediaController 打交道，播放器本体在 PlaybackService 里，
 * 这样按 Home 之后声音不会断。
 */
class PlayerController(private val context: Context, private val repo: DataRepository) {

    var state: PlayerState = PlayerState.IDLE
        private set
    var current: Station? = null
        private set

    var onState: ((PlayerState) -> Unit)? = null
    var onStation: ((Station?) -> Unit)? = null
    var onHint: ((String) -> Unit)? = null

    private var controller: MediaController? = null
    private val main = Handler(Looper.getMainLooper())
    private var pending: (() -> Unit)? = null
    private var pool: IntArray = IntArray(0)
    private var savedPool: List<Station>? = null
    private var pos: Int = 0
    private var consecutiveFails = 0
    private var stall: Runnable? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                consecutiveFails = 0
                clearStall()
                set(PlayerState.LIVE)
                // 过渡文案真出声了就清掉，否则会一直挂在 Dock 上
                onHint?.invoke("")
            } else if (state == PlayerState.LIVE) {
                set(PlayerState.PAUSED)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> if (controller?.playWhenReady == true) set(PlayerState.CONNECTING)
                Player.STATE_READY -> if (controller?.playWhenReady == false) set(PlayerState.PAUSED)
                Player.STATE_ENDED -> skip(1, auto = true)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            fail(error)
        }
    }

    fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching {
                controller = future.get().also { it.addListener(listener) }
                pending?.invoke()
                pending = null
                if (controller?.isPlaying == true) set(PlayerState.LIVE)
            }
        }, MoreExecutors.directExecutor())
    }

    fun release() {
        clearStall()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    fun play(station: Station, stations: IntArray? = null, saved: List<Station>? = null) {
        savedPool = saved
        pool = if (stations != null && stations.isNotEmpty()) {
            stations
        } else if (station.index >= 0) {
            intArrayOf(station.index)
        } else {
            IntArray(0)
        }
        pos = when {
            saved != null -> saved.indexOfFirst { it.id == station.id || it.url == station.url }
            stations != null -> stations.indexOf(station.index)
            else -> 0
        }.coerceAtLeast(0)
        current = station
        consecutiveFails = 0
        onStation?.invoke(station)
        start(station)
    }

    fun toggle() {
        val c = controller ?: return
        val st = current ?: return
        if (c.playWhenReady) {
            c.pause()
            set(PlayerState.PAUSED)
        } else {
            if (c.mediaItemCount == 0) start(st) else {
                c.play()
                set(PlayerState.CONNECTING)
            }
        }
    }

    /** 遥控器「暂停」键：只在真的在播时动作，避免把暂停误切成播放。 */
    fun pauseIfPlaying() {
        if (state == PlayerState.LIVE || state == PlayerState.CONNECTING) toggle()
    }

    /** 遥控器「播放」键：暂停或失败时恢复。 */
    fun resumeIfPaused() {
        when (state) {
            PlayerState.PAUSED -> toggle()
            PlayerState.FAILED -> retry()
            else -> Unit
        }
    }

    fun next() = skip(1, auto = false)
    fun prev() = skip(-1, auto = false)

    fun retry() {
        current?.let { start(it) }
    }

    private fun start(station: Station) {
        val task = Runnable {
            val c = controller
            if (c == null) {
                pending = { start(station) }
            } else {
                val item = MediaItem.Builder()
                    .setUri(station.url)
                    .setMediaId(station.id)
                    .apply { if (station.isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
                    .build()
                c.setMediaItem(item)
                c.prepare()
                c.play()
                set(PlayerState.CONNECTING)
                onHint?.invoke("")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) task.run() else main.post(task)
    }

    /**
     * 只要处于「连接中」就上 5 秒计时：到点还没出声就当这个台不通。
     * 起播缓冲和中途断流都会进 CONNECTING，所以两种情况都能覆盖。
     */
    private fun armStall() {
        clearStall()
        stall = Runnable {
            if (state != PlayerState.CONNECTING) return@Runnable
            consecutiveFails++
            Log.w(TAG, "${STALL_MS / 1000} 秒没出声，跳过「${current?.name}」（连续第 $consecutiveFails 个）")
            if (consecutiveFails >= MAX_FAILS) {
                set(PlayerState.FAILED)
                onHint?.invoke("连续 ${MAX_FAILS} 个台都连不上，先停一下")
                return@Runnable
            }
            onHint?.invoke("这个台 5 秒没出声，自动换下一个")
            skip(1, auto = true)
        }.also { main.postDelayed(it, STALL_MS) }
    }

    private fun clearStall() {
        stall?.let { main.removeCallbacks(it) }
        stall = null
    }

    private fun skip(delta: Int, auto: Boolean) {
        val c = controller
        val saved = savedPool
        val count = saved?.size ?: pool.size
        if (count == 0) return
        val next = pos + delta
        if (next !in 0 until count) {
            if (auto) {
                set(PlayerState.FAILED)
                onHint?.invoke("后面没有能播的台了")
            } else {
                onHint?.invoke(if (delta > 0) "已经是最后一个台" else "已经是第一个台")
            }
            return
        }
        pos = next
        onHint?.invoke("")
        val st = if (saved != null) saved[next] else repo.station(pool[next])
        current = st
        onStation?.invoke(st)
        start(st)
    }

    private fun fail(error: PlaybackException) {
        clearStall()
        consecutiveFails++
        Log.w(TAG, "播放失败「${current?.name}」code=${error.errorCodeName}（连续第 $consecutiveFails 个）")
        if (consecutiveFails >= MAX_FAILS) {
            set(PlayerState.FAILED)
            onHint?.invoke("连续 ${MAX_FAILS} 个台都播不出来，先停一下")
            return
        }
        onHint?.invoke("这个台播不出来，自动换下一个")
        set(PlayerState.FAILED)
        skip(1, auto = true)
    }

    private companion object {
        const val TAG = "CitywavePlay"
        /** 起播后多久没出声就换台。 */
        const val STALL_MS = 5_000L
        /** 连续这么多个台都失败就停下来，避免无限跳。 */
        const val MAX_FAILS = 6
    }

    private fun set(next: PlayerState) {
        if (state == next) return
        state = next
        if (next == PlayerState.CONNECTING) armStall() else clearStall()
        onState?.invoke(next)
    }
}
