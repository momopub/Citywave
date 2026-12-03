package com.fm.citywave.player

import android.view.KeyEvent

/**
 * MediaSessionService 和 MainActivity 在同一个进程里。
 *
 * 电视遥控器的媒体键有两种走法：发给当前窗口（走 MainActivity.dispatchKeyEvent），
 * 或者系统直接发给 MediaSession（这时候窗口收不到）。这里留一组钩子，
 * 让第二种情况也能落到同一套切台逻辑上。
 *
 * 钩子只在界面活着的时候有值；界面销毁后一定要 clear()，否则服务会调到
 * 一个已经死掉的 Activity 上。
 */
object MediaButtons {
    @Volatile
    var onNext: (() -> Unit)? = null

    @Volatile
    var onPrev: (() -> Unit)? = null

    @Volatile
    var onPlayPause: (() -> Unit)? = null

    fun clear() {
        onNext = null
        onPrev = null
        onPlayPause = null
    }

    /**
     * 媒体键 → 动作。界面和服务的判断口径都放在这里，避免两边不一致。
     *
     * 注意不要把这里接出去的动作又绕回 MediaSession 命令里（例如「没内容时
     * 播放」调 controller.play()），那会形成 命令→钩子→命令 的死循环。
     */
    fun actionFor(keyCode: Int): (() -> Unit)? = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> onNext

        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> onPrev

        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK -> onPlayPause

        else -> null
    }
}
