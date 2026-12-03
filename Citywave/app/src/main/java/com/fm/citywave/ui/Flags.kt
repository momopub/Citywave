package com.fm.citywave.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView

object Flags {
    private val cache = object : LruCache<String, Bitmap>(64) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun bitmap(context: Context, cc: String): Bitmap? {
        val key = cc.lowercase()
        cache.get(key)?.let { return it }
        val bmp = runCatching {
            context.assets.open("flags/$key.png").use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        cache.put(key, bmp)
        return bmp
    }

    fun into(view: ImageView, cc: String) {
        val bmp = bitmap(view.context, cc)
        if (bmp != null) view.setImageBitmap(bmp) else view.setImageDrawable(null)
    }
}
