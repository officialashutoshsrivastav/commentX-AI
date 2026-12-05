package com.commentx.ai

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import com.commentx.ai.domain.model.AdjustAction
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.overlay.PanelState
import com.commentx.ai.overlay.SuggestionUi
import com.commentx.ai.ui.overlay.AssistantPanel
import com.commentx.ai.ui.overlay.PanelActions
import com.commentx.ai.ui.theme.CommentXTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Drives the stateless panel through the core flows without needing overlay permission. */
class PanelFlowTest {
    @get:Rule val rule = createComposeRule()

    private class Recorder : PanelActions {
        val calls = mutableListOf<String>()
        override fun onCapture() { calls += "capture" }
        override fun onReadPost() { calls += "read" }
        override fun onManual() { calls += "manual" }
        override fun onSubmit(author: String, text: String, source: PostSource) { calls += "submit:$text" }
        override fun onPasteFromClipboard(): String? = null
        override fun onCopy(key: String, text: String) { calls += "copy:$key" }
        override fun onRegenerateAll(overrides: GenerationOverrides) { calls += "regen" }
        override fun onAdjust(key: String, action: AdjustAction, tone: WritingTone?) { calls += "adjust:$key:${action.apiKey}" }
        override fun onRetry() { calls += "retry" }
        override fun onBackToMenu() { calls += "menu" }
        override fun onMinimize() { calls += "min" }
        override fun onClose() { calls += "close" }
        override fun onHideAssistant() { calls += "hide" }
    }

    private fun show(state: PanelState, actions: PanelActions, reader: Boolean = false) = rule.setContent {
        CommentXTheme { AssistantPanel(state, actions, readPostAvailable = reader, maxHeight = 600.dp) }
    }

    @Test fun menuOffersCaptureAndPasteAndHidesReaderWhenUnsupported() {
        val rec = Recorder()
        show(PanelState.Menu(), rec)
        rule.onNodeWithText("Capture screen").assertIsDisplayed().performClick()
        rule.onNodeWithText("Paste text").performClick()
        rule.onNodeWithText("Read post").assertDoesNotExist()
        assertEquals(listOf("capture", "manual"), rec.calls)
    }

    @Test fun readPostAppearsWhenReaderIsConnected() {
        show(PanelState.Menu(), Recorder(), reader = true)
        rule.onNodeWithText("Read post").assertIsDisplayed()
    }

    @Test fun generateStaysDisabledUntilPostIsLongEnough() {
        val rec = Recorder()
        show(PanelState.Review("", "", PostSource.MANUAL), rec)
        rule.onNodeWithText("Generate comments").assertIsNotEnabled()
        rule.onNodeWithText("Post text").performTextInput("Our team shipped offline mode last week and learned a lot.")
        rule.onNodeWithText("Generate comments").assertIsEnabled().performClick()
        assertEquals(1, rec.calls.size)
        assert(rec.calls.single().startsWith("submit:Our team shipped"))
    }

    @Test fun copyingASuggestionReportsItAndShowsConfirmation() {
        val rec = Recorder()
        val comment = GeneratedComment("k1", CommentStyle.TECHNICAL, "Deferring init is underrated. Did baseline profiles help cold start?")
        val state = mutableStateOf<PanelState>(
            PanelState.Results(ExtractedPost("Priya", "Post body text goes here for the test."), "", listOf(SuggestionUi(comment)))
        )
        rule.setContent {
            CommentXTheme { AssistantPanel(state.value, rec, false, 600.dp) }
        }
        rule.onNodeWithText("Technical").assertIsDisplayed()
        rule.onNodeWithContentDescription("Copy comment").performClick()
        assertEquals(listOf("copy:k1"), rec.calls)
        // the service flips `copied` after the clipboard write; the card must then confirm visually
        state.value = (state.value as PanelState.Results).copy(items = listOf(SuggestionUi(comment, copied = true)))
        rule.onNodeWithContentDescription("Copied").assertIsDisplayed()
    }

    @Test fun failureOffersRetry() {
        val rec = Recorder()
        val post = ExtractedPost("A", "Some post text that is long enough")
        show(PanelState.Failed(post, "No connection. Check your internet and try again.", com.commentx.ai.core.ErrorKind.NETWORK), rec)
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), rec.calls)
    }
}
