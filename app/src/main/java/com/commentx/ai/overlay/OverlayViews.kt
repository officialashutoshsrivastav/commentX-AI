package com.commentx.ai.overlay

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.hypot

/**
 * Root of the floating bubble window. It swallows all touches itself so a drag moves the window
 * (raw screen coordinates; no jitter) and a tap toggles the panel. The Compose child is purely visual.
 */
class BubbleTouchLayout(context: Context) : FrameLayout(context) {
    var onTap: () -> Unit = {}
    var onDragStart: () -> Unit = {}
    var onDrag: (dx: Float, dy: Float) -> Unit = { _, _ -> }
    var onDragEnd: () -> Unit = {}

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = e.rawX; lastY = e.rawY; dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                    dragging = true
                    onDragStart()
                }
                if (dragging) {
                    onDrag(e.rawX - lastX, e.rawY - lastY)
                    lastX = e.rawX; lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> if (dragging) onDragEnd() else performClick()
            MotionEvent.ACTION_CANCEL -> if (dragging) onDragEnd()
        }
        return true
    }

    // Also invoked by TalkBack's "double tap to activate".
    override fun performClick(): Boolean {
        super.performClick()
        onTap()
        return true
    }
}

/** Root of the panel window; forwards Back (when the panel is focusable) to minimise it. */
class PanelRootLayout(context: Context) : FrameLayout(context) {
    var onBack: () -> Unit = {}

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
