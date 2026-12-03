package com.fm.citywave.player

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionResult
import androidx.core.app.NotificationCompat
import com.fm.citywave.MainActivity
import com.fm.citywave.R

class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(5_000, 20_000, 1_500, 2_500)
            .build()
        val exo = ExoPlayer.Builder(this)
            .setLoadControl(load)
            .build()
        exo.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        exo.setHandleAudioBecomingNoisy(true)
        exo.setWakeMode(C.WAKE_MODE_NETWORK)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        session = MediaSession.Builder(this, exo)
            .setSessionActivity(open)
            .setCallback(ButtonBridge())
            .build()
        player = exo

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.playback_channel)
                .setNotificationId(1001)
                .build()
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * 系统把媒体键当广播发给服务时（ACTION_MEDIA_BUTTON，服务会被
     * startForegroundService 拉起）在这里先截下来。
     *
     * 不截的两个坑（真机都复现过）：
     * 1) media3 的 legacy 分发在本机固件上会因为 controller 包名为空，
     *    在 MediaSessionManager$RemoteUserInfo 里抛 IllegalArgumentException 崩进程；
     * 2) 服务是 startForegroundService 拉起的，没内容在播时 media3 不会自己转前台
     *    （它只在 playWhenReady 且 READY/BUFFERING 时才 startForeground），
     *    拖过 5 秒系统按 ANR 杀掉整个进程。
     *
     * 坑 1 的准确边界（反编译 media3-session 1.4.1 确认）：
     * MediaSessionLegacyStub.onMediaButtonEvent → MediaSessionCompat$MediaSessionImplApi28
     * .getCurrentControllerInfo() → 用系统给的 RemoteUserInfo 重新包一层，包名为空就抛异常。
     * 这个空包名只有 adb 的 `cmd media_session dispatch` 会给；遥控器媒体键 / `input keyevent`
     * 走的是窗口（MainActivity.dispatchKeyEvent）那条路，实测不会走到这里。
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Intent.ACTION_MEDIA_BUTTON) {
            handleMediaButton(intent)
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun handleMediaButton(intent: Intent) {
        val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
        val action = event?.let { MediaButtons.actionFor(it.keyCode) }
        if (action == null) {
            // 界面没在跑（钩子为空），或者这个键没人管：立刻收尾。
            parkAndStop()
            return
        }
        Log.w(TAG, "服务收到媒体键 ${event.keyCode}，交给界面处理")
        action.invoke()
        // 界面接手后一般马上开始缓冲，media3 会自己转前台；万一没有（比如后面没台了），
        // 这里兜一次，避免前台服务超时。
        armForegroundGuard()
    }

    private val foregroundGuard = Runnable {
        val playing = player?.playWhenReady == true
        if (!playing && !isForegroundNow()) {
            Log.w(TAG, "媒体键拉起服务但没在播，收尾避免前台服务超时")
            parkAndStop()
        }
    }

    private fun armForegroundGuard() {
        main.removeCallbacks(foregroundGuard)
        main.postDelayed(foregroundGuard, FOREGROUND_GRACE_MS)
    }

    private fun isForegroundNow(): Boolean = try {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
    } catch (t: Throwable) {
        false
    }

    /**
     * 被 startForegroundService 拉起又没内容可播时的收尾动作：
     * 先把前台服务的要求补上，再撤掉通知并停自己。只 stopSelf() 不足以
     * 保证系统放过我们，所以补一次 startForeground 更稳。
     */
    private fun parkAndStop() {
        main.removeCallbacks(foregroundGuard)
        runCatching { startForeground(1001, parkNotification()) }
            .onFailure { Log.w(TAG, "补前台失败：${it.message}") }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun parkNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm.getNotificationChannel(CHANNEL_ID) == null
        ) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.playback_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.app_icon)
            .setContentTitle(getString(R.string.app_name))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    /** 系统把媒体键直接发给会话时，转给 UI 侧的切台逻辑。 */
    private class ButtonBridge : MediaSession.Callback {
        /**
         * 钩子执行期间收到的命令直接走默认处理。
         * 界面动作常常会再调一次 controller（play/pause/setMediaItem），
         * 不隔开就会变成 命令→钩子→命令 的无限递归（真机上是 StackOverflowError）。
         */
        private var inHook = false

        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            val hook = when (playerCommand) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                    MediaButtons.onNext
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                    MediaButtons.onPrev
                else -> null
            }
            if (hook == null || inHook) {
                return super.onPlayerCommandRequest(session, controller, playerCommand)
            }
            inHook = true
            try {
                hook.invoke()
            } finally {
                inHook = false
            }
            return SessionResult.RESULT_SUCCESS
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        main.removeCallbacks(foregroundGuard)
        session?.release()
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private companion object {
        const val TAG = "CitywaveSvc"
        const val CHANNEL_ID = "citywave_playback"
        /** 给界面留出开始缓冲的时间，超过它还没在播就当作没人接手。 */
        const val FOREGROUND_GRACE_MS = 3_500L
    }
}
