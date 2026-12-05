package com.commentx.ai.overlay

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.commentx.ai.R
import com.commentx.ai.accessibility.PostReaderAccessibilityService
import com.commentx.ai.capture.CaptureBus
import com.commentx.ai.capture.CaptureConsentActivity
import com.commentx.ai.capture.CaptureEvent
import com.commentx.ai.core.dp
import com.commentx.ai.core.realScreenSize
import com.commentx.ai.domain.model.AdjustAction
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.SettingsRepository
import com.commentx.ai.domain.usecase.ExtractPostUseCase
import com.commentx.ai.ui.overlay.AssistantPanel
import com.commentx.ai.ui.overlay.BubbleContent
import com.commentx.ai.ui.overlay.PanelActions
import com.commentx.ai.ui.theme.CommentXTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hosts the floating bubble and the suggestions panel as two TYPE_APPLICATION_OVERLAY windows.
 * Both render Compose through ComposeView, which needs this service to act as a lifecycle,
 * saved-state and view-model-store owner.
 */
@AndroidEntryPoint
class OverlayService : LifecycleService(), SavedStateRegistryOwner, ViewModelStoreOwner {

    @Inject lateinit var holder: AssistantStateHolder
    @Inject lateinit var captureBus: CaptureBus
    @Inject lateinit var settingsRepo: SettingsRepository
    @Inject lateinit var extractPost: ExtractPostUseCase

    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private lateinit var wm: WindowManager
    private var bubbleView: BubbleTouchLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: PanelRootLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var panelShown = false
    private var settingsLoaded = false
    private var previousState: PanelState = PanelState.Menu()

    private var settingsState by mutableStateOf(AppSettings())
    private var processing by mutableStateOf(false)
    private var readerConnected by mutableStateOf(false)
    private val panelMaxHeightDp = mutableIntStateOf(480)

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)

        Notifications.ensureChannels(this)
        ServiceCompat.startForeground(
            this, Notifications.ID_ASSISTANT, Notifications.assistant(this),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )

        // The user can revoke "Display over other apps" at any time.
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        holder.attach(lifecycleScope)
        try {
            createBubble()
        } catch (e: Exception) {
            Log.w(TAG, "Could not add the bubble window", e)
            stopSelf()
            return
        }
        updatePanelMaxHeight()
        observe()
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Not sticky: Android 12+ forbids restarting a foreground service from the background.
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation / fold / split-screen: re-clamp the bubble and resize the panel.
        applyBubblePosition()
        updatePanelMaxHeight()
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        removePanel()
        bubbleView?.let { runCatching { wm.removeView(it) } }
        bubbleView = null
        store.clear()
        _running.value = false
        super.onDestroy()
    }

    // ------------------------------------------------------------------ observers

    private fun observe() {
        lifecycleScope.launch {
            settingsRepo.settings.collect { s ->
                val sizeChanged = s.bubbleSize != settingsState.bubbleSize
                settingsState = s
                if (!settingsLoaded || sizeChanged) {
                    settingsLoaded = true
                    applyBubblePosition()
                }
            }
        }
        lifecycleScope.launch {
            holder.state.collect { s ->
                processing = s is PanelState.Capturing || s is PanelState.Generating
                updatePanelFocusability(s)
                // Generation finished while the panel was minimised: bring it back.
                val finished = s is PanelState.Results || s is PanelState.Failed
                if (previousState is PanelState.Generating && finished && !panelShown) showPanel()
                previousState = s
            }
        }
        lifecycleScope.launch {
            PostReaderAccessibilityService.connected.collect { readerConnected = it }
        }
        lifecycleScope.launch {
            captureBus.events.collect { event ->
                setOverlaysVisible(true)
                when (event) {
                    is CaptureEvent.Success -> holder.showReview(event.post)
                    is CaptureEvent.Failure -> holder.showMenu(event.message)
                    CaptureEvent.Cancelled -> holder.showMenu("Screen capture was cancelled. Nothing was read.")
                }
                showPanel()
            }
        }
    }

    // ------------------------------------------------------------------ bubble

    private fun bubbleWindowPx() = dp(settingsState.bubbleSize.dp + 16)

    private fun createBubble() {
        val layout = BubbleTouchLayout(this).apply {
            contentDescription = getString(R.string.bubble_description)
            onTap = { if (panelShown) hidePanel() else showPanel() }
            onDragStart = { snapAnimator?.cancel() }
            onDrag = { dx, dy -> moveBubble(dx, dy) }
            onDragEnd = { snapToEdge() }
        }
        val compose = ComposeView(this).apply {
            setContent {
                CommentXTheme(settingsState.themeMode) {
                    BubbleContent(
                        sizeDp = settingsState.bubbleSize.dp,
                        pulse = settingsState.bubblePulse,
                        processing = processing,
                    )
                }
            }
        }
        layout.addView(compose)
        attachOwners(layout)

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }

        bubbleView = layout
        bubbleParams = params
        // Default: near the right edge. Re-applied once saved settings load.
        val screen = realScreenSize()
        params.x = screen.width - bubbleWindowPx()
        params.y = (0.35f * screen.height).toInt()
        wm.addView(layout, params)
    }

    private fun applyBubblePosition() {
        val p = bubbleParams ?: return
        val v = bubbleView ?: return
        val screen = realScreenSize()
        val w = bubbleWindowPx()
        p.x = if (settingsState.bubbleOnRight) screen.width - w else 0
        p.y = (settingsState.bubbleYFraction * (screen.height - w)).toInt().coerceIn(minY(), maxY(screen.height, w))
        safeUpdate(v, p)
    }

    private fun minY() = dp(24)
    private fun maxY(screenHeight: Int, w: Int) = (screenHeight - w - dp(24)).coerceAtLeast(minY())

    private fun moveBubble(dx: Float, dy: Float) {
        val p = bubbleParams ?: return
        val v = bubbleView ?: return
        val screen = realScreenSize()
        val w = bubbleWindowPx()
        p.x = (p.x + dx.toInt()).coerceIn(0, screen.width - w)
        p.y = (p.y + dy.toInt()).coerceIn(minY(), maxY(screen.height, w))
        safeUpdate(v, p)
    }

    /** Glides the bubble to the nearest screen edge and remembers the side and height. */
    private fun snapToEdge() {
        val p = bubbleParams ?: return
        val v = bubbleView ?: return
        val screen = realScreenSize()
        val w = bubbleWindowPx()
        val right = p.x + w / 2 > screen.width / 2
        val target = if (right) screen.width - w else 0
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(p.x, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                p.x = it.animatedValue as Int
                safeUpdate(v, p)
            }
            start()
        }
        val fraction = (p.y.toFloat() / (screen.height - w).coerceAtLeast(1)).coerceIn(0f, 1f)
        lifecycleScope.launch {
            settingsRepo.update { it.copy(bubbleOnRight = right, bubbleYFraction = fraction) }
        }
    }

    // ------------------------------------------------------------------ panel

    private fun showPanel() {
        if (panelShown) return
        val root = PanelRootLayout(this).apply { onBack = { hidePanel() } }
        val compose = ComposeView(this).apply {
            setContent {
                CommentXTheme(settingsState.themeMode) {
                    val state by holder.state.collectAsState()
                    AssistantPanel(
                        state = state,
                        actions = actions,
                        readPostAvailable = readerConnected,
                        maxHeight = panelMaxHeightDp.intValue.dp,
                    )
                }
            }
        }
        root.addView(compose)
        attachOwners(root)

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            panelFlags(holder.state.value),
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        try {
            wm.addView(root, params)
        } catch (e: Exception) {
            Log.w(TAG, "Could not add the panel window", e)
            return
        }
        panelView = root
        panelParams = params
        panelShown = true
    }

    private fun hidePanel() {
        removePanel()
    }

    private fun removePanel() {
        panelView?.let { runCatching { wm.removeView(it) } }
        panelView = null
        panelParams = null
        panelShown = false
    }

    /** Touches outside the panel always reach LinkedIn. Only the text editor needs keyboard focus. */
    private fun panelFlags(state: PanelState): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (state !is PanelState.Review) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return flags
    }

    private fun updatePanelFocusability(state: PanelState) {
        val v = panelView ?: return
        val p = panelParams ?: return
        p.flags = panelFlags(state)
        safeUpdate(v, p)
    }

    private fun updatePanelMaxHeight() {
        val density = resources.displayMetrics.density
        panelMaxHeightDp.intValue = (realScreenSize().height / density * 0.6f).toInt().coerceAtLeast(320)
    }

    private fun setOverlaysVisible(visible: Boolean) {
        val v = if (visible) View.VISIBLE else View.INVISIBLE
        bubbleView?.visibility = v
        panelView?.visibility = v
    }

    private fun safeUpdate(view: View, params: WindowManager.LayoutParams) {
        if (view.isAttachedToWindow) runCatching { wm.updateViewLayout(view, params) }
    }

    private fun attachOwners(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
    }

    // ------------------------------------------------------------------ actions

    private fun startCapture() {
        holder.beginCapture()
        try {
            startActivity(Intent(this, CaptureConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // Hide our own windows so they don't appear in the screenshot.
            setOverlaysVisible(false)
        } catch (e: Exception) {
            holder.showMenu("Couldn't open the screen-capture prompt. Open CommentX AI and try again.")
        }
    }

    private fun readPost() {
        val reader = PostReaderAccessibilityService.instance
        val screen = reader?.readLinkedIn()
        if (reader == null || screen == null) {
            holder.showMenu("Open a LinkedIn post first, then tap Read Post.")
            return
        }
        extractPost.fromLines(screen.lines, screen.screenHeight, PostSource.ACCESSIBILITY).fold(
            onSuccess = { holder.showReview(it) },
            onFailure = { holder.showMenu(it.message) },
        )
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("CommentX AI comment", text))
    }

    /** Reading the clipboard only works while our panel has input focus (manual paste mode). */
    private fun readClipboard(): String? {
        val cm = getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private val actions = object : PanelActions {
        override fun onCapture() = startCapture()
        override fun onReadPost() = readPost()
        override fun onManual() = holder.startManual()
        override fun onSubmit(author: String, text: String, source: PostSource) = holder.submit(author, text, source)
        override fun onPasteFromClipboard(): String? = readClipboard()
        override fun onCopy(key: String, text: String) {
            copyToClipboard(text)
            holder.markCopied(key)
        }
        override fun onRegenerateAll(overrides: GenerationOverrides) = holder.regenerateAll(overrides)
        override fun onAdjust(key: String, action: AdjustAction, tone: WritingTone?) = holder.adjust(key, action, tone)
        override fun onRetry() = holder.retry()
        override fun onBackToMenu() = holder.showMenu()
        override fun onMinimize() = hidePanel()
        override fun onClose() {
            holder.showMenu()
            hidePanel()
        }
        override fun onHideAssistant() = stopSelf()
    }

    companion object {
        private const val TAG = "OverlayService"
        const val ACTION_STOP = "com.commentx.ai.action.STOP"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
