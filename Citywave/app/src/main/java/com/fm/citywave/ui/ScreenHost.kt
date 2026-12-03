package com.fm.citywave.ui

import android.content.Context
import android.view.View
import android.widget.FrameLayout

class ScreenHost(context: Context) : FrameLayout(context) {

    private val stack = ArrayDeque<Screen>()
    val current: Screen? get() = stack.lastOrNull()

    fun openRoot(screen: Screen) {
        detachTop()
        while (stack.isNotEmpty()) stack.removeLast()
        stack.addLast(screen)
        attach(screen)
    }

    fun push(screen: Screen) {
        current?.onHidden()
        current?.root()?.let { removeView(it) }
        stack.addLast(screen)
        attach(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        detachTop()
        stack.removeLast()
        val back = stack.last()
        addView(back.root(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        back.onShown()
        return true
    }

    fun backToRoot(): String? {
        while (stack.size > 1) pop()
        return current?.tag
    }

    private fun detachTop() {
        val top = stack.lastOrNull() ?: return
        top.onHidden()
        removeView(top.root())
    }

    private fun attach(screen: Screen) {
        val view: View = screen.root()
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        screen.onShown()
    }
}
