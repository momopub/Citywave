package com.fm.citywave.ui.stations

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import com.fm.citywave.model.Station
import com.fm.citywave.ui.Ui

class StationAdapter(
    private val context: Context,
    var count: Int,
    private val source: (Int) -> Station,
    private val favorite: (Station) -> Boolean,
    private val onClick: (Int, Station) -> Unit,
    private val onFocus: (Int) -> Unit,
) : RecyclerView.Adapter<StationAdapter.Holder>() {

    inner class Holder(val wrap: FrameLayout, val row: StationRow) : RecyclerView.ViewHolder(wrap)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val wrap = FrameLayout(context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(context, 5.9f)
            )
            setPadding(0, 0, 0, Ui.u(context, 0.85f))
        }
        val row = StationRow(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        wrap.addView(row)
        return Holder(wrap, row)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val st = source(position)
        holder.row.bind(st, position + 1, favorite(st))
        holder.row.setOnClickListener { onClick(position, st) }
        holder.row.setOnFocusChangeListener { _, has ->
            if (has) onFocus(position)
        }
    }

    override fun getItemCount(): Int = count
}
