package com.commentx.ai.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.commentx.ai.domain.parser.OcrLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenText(val lines: List<OcrLine>, val screenHeight: Int)

/**
 * OPTIONAL "Read Post" support. Off until the user enables it in system Accessibility settings
 * after reading the in-app disclosure.
 *
 * What it does:  when (and only when) the user taps "Read Post", returns the visible text of the
 *                LinkedIn window so it can be shown for review.
 * What it never does: listen to events, click, scroll, type, gesture, read password/editable
 *                fields, run for any other app, or send anything anywhere on its own.
 *
 * Google Play treats accessibility use that is not for disabled users as a restricted use that
 * needs a declaration. If you don't want that, delete this service, its manifest entry and its
 * xml config: Screenshot and Paste modes are fully independent of it.
 */
class PostReaderAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit // intentionally ignored

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        _connected.value = false
        return super.onUnbind(intent)
    }

    /** Visible, non-editable text in the LinkedIn window, or null if LinkedIn isn't on screen. */
    fun readLinkedIn(): ScreenText? {
        val root = windows.firstNotNullOfOrNull { w -> w.root?.takeIf { it.packageName == LINKEDIN } } ?: return null
        val out = mutableListOf<OcrLine>()
        collect(root, out, 0)
        return ScreenText(out, resources.displayMetrics.heightPixels)
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<OcrLine>, depth: Int) {
        if (depth > MAX_DEPTH || out.size > MAX_NODES) return
        if (node.isVisibleToUser && !node.isPassword && !node.isEditable) {
            val text = node.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                val r = Rect()
                node.getBoundsInScreen(r)
                if (!r.isEmpty) out += OcrLine(text, r.left, r.top, r.right, r.bottom)
            }
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, depth + 1) }
    }

    companion object {
        private const val LINKEDIN = "com.linkedin.android"
        private const val MAX_DEPTH = 60
        private const val MAX_NODES = 400

        @Volatile
        var instance: PostReaderAccessibilityService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()
    }
}
