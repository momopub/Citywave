package com.fm.citywave.ui.stations

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.fm.citywave.model.Station
import com.fm.citywave.ui.C
import com.fm.citywave.ui.Glyph
import com.fm.citywave.ui.Ui

/** 电台列表的一行：国旗 + 台名/地区 + 类型/语言/码率 + 收藏心。 */
class StationRow(context: Context) : LinearLayout(context) {

    private val flag = Ui.FlagBox(context)
    private val num: TextView
    private val name: TextView
    private val sub: TextView
    private val genre: TextView
    private val lang: TextView
    private val br: TextView
    private val heart: Glyph

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.u(context, 1.1f), 0, Ui.u(context, 1.2f), 0)
        Ui.attachFocus(this, 1.35f, scale = 1.008f)
        tag = "row"

        num = Ui.text(context, "", 1.24f, Ui.dim(C.dim, 0.7f), 500).apply {
            gravity = Gravity.CENTER
        }
        addView(num, LayoutParams(Ui.u(context, 1.9f), LayoutParams.MATCH_PARENT))

        flag.layoutParams = LayoutParams(Ui.u(context, 2.35f), Ui.u(context, 1.6f))
        addView(flag)

        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.u(context, 1.0f), 0, 0, 0)
        }
        name = Ui.text(context, "", 1.78f, C.text, 600)
        sub = Ui.text(context, "", 1.28f, C.dim, 400).apply {
            setPadding(0, Ui.u(context, 0.26f), 0, 0)
        }
        texts.addView(name, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        texts.addView(sub, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        genre = chip(context, 7.2f)
        lang = chip(context, 5.9f)
        br = chip(context, 5.2f)
        addView(genre)
        addView(lang, LayoutParams(Ui.u(context, 5.9f), Ui.u(context, 3.0f)).apply {
            leftMargin = Ui.u(context, 0.55f)
        })
        addView(br, LayoutParams(Ui.u(context, 5.2f), Ui.u(context, 3.0f)).apply {
            leftMargin = Ui.u(context, 0.55f)
        })

        heart = Glyph(context, Glyph.Kind.HEART, C.dim, 1.9f).apply {
            layoutParams = LayoutParams(Ui.u(context, 1.9f), Ui.u(context, 1.9f))
        }
        addView(heart, LayoutParams(Ui.u(context, 1.9f), Ui.u(context, 1.9f)).apply {
            leftMargin = Ui.u(context, 0.9f)
        })
    }

    private fun chip(context: Context, widthU: Float): TextView =
        Ui.text(context, "", 1.26f, C.dim, 500).apply {
            background = Ui.glass(context, 99f, topAlpha = 0x14, bottomAlpha = 0x0C, border = false)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(Ui.u(context, widthU), Ui.u(context, 3.0f))
        }

    fun bind(station: Station, number: Int, favorite: Boolean) {
        num.text = if (number > 0) number.toString() else ""
        name.text = station.name
        val city = if (station.cityZh.isNotEmpty()) " · ${station.cityZh}" else ""
        sub.text = "${station.countryZh}$city"
        genre.text = station.genreZh
        lang.text = station.langZh
        br.text = station.bitrate
        flag.set(station.cc)
        heart.kind = if (favorite) Glyph.Kind.HEART_FILL else Glyph.Kind.HEART
        heart.tint = if (favorite) C.accent else Ui.dim(C.dim, 0.55f)
        heart.invalidate()
    }
}
