package com.fm.citywave.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.fm.citywave.model.Station
import com.fm.citywave.player.PlayerState

/**
 * 子页面底部的迷你播放条：始终能看见在播什么，并能直接控制。
 * 首页不用它（首页有整块 hero）。
 */
class NowBar(
    context: Context,
    onPlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onFav: () -> Unit,
) : LinearLayout(context) {

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val flag = Ui.FlagBox(context)
    private val name: TextView
    private val meta: TextView
    private val status: TextView
    private val statusGlyph: Glyph
    private val playGlyph: Glyph
    private val favGlyph: Glyph
    private val volumeFill: View
    private val volumeText: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.glass(context, 1.75f, topAlpha = 0x1C, bottomAlpha = 0x10)
        setPadding(Ui.u(context, 1.5f), 0, Ui.u(context, 1.5f), 0)

        flag.layoutParams = LayoutParams(Ui.u(context, 2.4f), Ui.u(context, 1.65f))
        addView(flag)

        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = Ui.u(context, 1.0f) }
        }
        name = Ui.text(context, "还没有在播放", 1.62f, C.dim, 600)
        meta = Ui.text(context, "", 1.24f, C.dim, 400).apply {
            setPadding(0, Ui.u(context, 0.22f), 0, 0)
        }
        texts.addView(name)
        texts.addView(meta)
        addView(texts)

        val statusBox = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(context, 1.4f), 0, Ui.u(context, 1.4f), 0)
        }
        statusGlyph = Glyph(context, Glyph.Kind.EQUALIZER, C.dim, 1.5f).apply {
            layoutParams = LayoutParams(Ui.u(context, 1.5f), Ui.u(context, 1.5f))
        }
        status = Ui.text(context, "按确定开始播放", 1.3f, C.dim, 500).apply {
            setPadding(Ui.u(context, 0.55f), 0, 0, 0)
        }
        statusBox.addView(statusGlyph)
        statusBox.addView(status)
        addView(statusBox)

        val favBtn = W.iconCircle(context, Glyph.Kind.HEART, 3.7f, 1.75f, onFav).apply {
            layoutParams = LayoutParams(Ui.u(context, 3.7f), Ui.u(context, 3.7f))
        }
        favGlyph = favBtn.getChildAt(0) as Glyph
        addView(favBtn)

        addView(W.iconCircle(context, Glyph.Kind.PREV, 4.0f, 1.85f, onPrev).apply {
            layoutParams = LayoutParams(Ui.u(context, 4.0f), Ui.u(context, 4.0f))
                .apply { leftMargin = Ui.u(context, 0.7f) }
        })
        val playBtn = W.iconCircle(context, Glyph.Kind.PLAY, 4.6f, 2.1f, onPlay, filled = true).apply {
            layoutParams = LayoutParams(Ui.u(context, 4.6f), Ui.u(context, 4.6f))
                .apply { leftMargin = Ui.u(context, 0.7f) }
        }
        playGlyph = playBtn.getChildAt(0) as Glyph
        addView(playBtn)
        addView(W.iconCircle(context, Glyph.Kind.NEXT, 4.0f, 1.85f, onNext).apply {
            layoutParams = LayoutParams(Ui.u(context, 4.0f), Ui.u(context, 4.0f))
                .apply { leftMargin = Ui.u(context, 0.7f) }
        })

        val vol = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(context, 1.4f), 0, 0, 0)
        }
        vol.addView(Glyph(context, Glyph.Kind.VOLUME, C.dim, 1.5f).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.u(context, 1.5f), Ui.u(context, 1.5f))
        })
        val track = LinearLayout(context).apply {
            background = Ui.card(context, 0x1FFFFFFF, 99f)
            layoutParams = LinearLayout.LayoutParams(Ui.u(context, 6.4f), Ui.u(context, 0.34f))
                .apply { leftMargin = Ui.u(context, 0.6f) }
        }
        volumeFill = View(context).apply {
            background = Ui.card(context, C.accent, 99f)
        }
        track.addView(volumeFill, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.62f))
        vol.addView(track)
        volumeText = Ui.text(context, "62", 1.18f, C.dim, 400).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.u(context, 0.6f), 0, 0, 0)
        }
        vol.addView(volumeText)
        addView(vol)
        updateVolume()
    }

    fun update(station: Station?, state: PlayerState, favorite: Boolean, hint: String) {
        if (station == null) {
            name.text = "还没有在播放"
            name.setTextColor(C.dim)
            meta.text = "从首页随机听或列表里选一个台"
            flag.set("zz")
            flag.visibility = View.INVISIBLE
        } else {
            name.text = station.name
            name.setTextColor(C.text)
            val city = if (station.cityZh.isNotEmpty()) " · ${station.cityZh}" else ""
            meta.text = "${station.countryZh}$city · ${station.genreZh} · ${station.langZh}"
            flag.visibility = View.VISIBLE
            flag.set(station.cc)
        }
        val text = when {
            hint.isNotEmpty() -> hint
            state == PlayerState.CONNECTING -> "正在连接…"
            state == PlayerState.LIVE -> "直播中"
            state == PlayerState.PAUSED -> "已暂停"
            state == PlayerState.FAILED -> "播放失败，按下一个换台"
            else -> "按确定开始播放"
        }
        status.text = text
        val warn = state == PlayerState.CONNECTING || state == PlayerState.FAILED || hint.isNotEmpty()
        status.setTextColor(if (warn) C.accent else C.dim)
        statusGlyph.tint = if (warn) C.accent else C.dim
        statusGlyph.invalidate()

        val playing = state == PlayerState.LIVE || state == PlayerState.CONNECTING
        playGlyph.kind = if (playing) Glyph.Kind.PAUSE else Glyph.Kind.PLAY
        playGlyph.invalidate()
        favGlyph.kind = if (favorite) Glyph.Kind.HEART_FILL else Glyph.Kind.HEART
        favGlyph.tint = if (favorite) C.accent else C.dim
        favGlyph.invalidate()
        updateVolume()
    }

    fun updateVolume() {
        val am = audio ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val v = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val pct = (v * 100 / max).coerceIn(0, 100)
        val lp = volumeFill.layoutParams as LinearLayout.LayoutParams
        lp.weight = pct.toFloat().coerceAtLeast(0.01f)
        volumeFill.layoutParams = lp
        volumeText.text = pct.toString()
    }
}
