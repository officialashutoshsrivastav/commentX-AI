package com.commentx.ai.overlay

import com.commentx.ai.core.ErrorKind
import com.commentx.ai.core.errorKind
import com.commentx.ai.core.userMessage
import com.commentx.ai.domain.model.AdjustAction
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.parser.PostParser
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.usecase.AdjustCommentUseCase
import com.commentx.ai.domain.usecase.GenerateCommentsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SuggestionUi(
    val comment: GeneratedComment,
    val busy: Boolean = false,
    val copied: Boolean = false,
)

sealed interface PanelState {
    data class Menu(val notice: String? = null) : PanelState
    data object Capturing : PanelState

    /** Editable extracted/pasted post, shown before anything is sent to the AI. */
    data class Review(
        val author: String,
        val text: String,
        val source: PostSource,
        val truncated: Boolean = false,
    ) : PanelState

    data class Generating(val post: ExtractedPost) : PanelState

    data class Results(
        val post: ExtractedPost,
        val summary: String,
        val items: List<SuggestionUi>,
        val overrides: GenerationOverrides = GenerationOverrides(),
        val notice: String? = null,
        val regenerating: Boolean = false,
    ) : PanelState

    data class Failed(val post: ExtractedPost?, val message: String, val kind: ErrorKind) : PanelState
}

/** All the assistant's non-Android logic. The service owns one and drives the UI from [state]. */
class AssistantStateHolder @Inject constructor(
    private val generateComments: GenerateCommentsUseCase,
    private val adjustComment: AdjustCommentUseCase,
    private val history: HistoryRepository,
) {
    private lateinit var scope: CoroutineScope
    private var job: Job? = null
    private val _state = MutableStateFlow<PanelState>(PanelState.Menu())
    val state: StateFlow<PanelState> = _state.asStateFlow()

    fun attach(scope: CoroutineScope) {
        this.scope = scope
    }

    fun showMenu(notice: String? = null) {
        job?.cancel()
        _state.value = PanelState.Menu(notice)
    }

    fun beginCapture() {
        job?.cancel()
        _state.value = PanelState.Capturing
    }

    fun showReview(post: ExtractedPost) {
        _state.value = PanelState.Review(post.author, post.text, post.source, post.truncated)
    }

    fun startManual() {
        job?.cancel()
        _state.value = PanelState.Review("", "", PostSource.MANUAL)
    }

    fun submit(author: String, text: String, source: PostSource) {
        runGeneration(PostParser.buildPost(author, text, source), GenerationOverrides(), previous = null)
    }

    fun regenerateAll(overrides: GenerationOverrides) {
        val current = _state.value as? PanelState.Results ?: return
        _state.value = current.copy(regenerating = true, notice = null, overrides = overrides)
        runGeneration(current.post, overrides, previous = current.copy(overrides = overrides))
    }

    fun retry() {
        val failed = _state.value as? PanelState.Failed ?: return
        failed.post?.let { runGeneration(it, GenerationOverrides(), previous = null) } ?: showMenu()
    }

    fun adjust(key: String, action: AdjustAction, tone: WritingTone? = null) {
        val current = _state.value as? PanelState.Results ?: return
        val item = current.items.firstOrNull { it.comment.key == key } ?: return
        updateItem(key) { it.copy(busy = true) }
        scope.launch {
            adjustComment(current.post, item.comment, action, tone, current.overrides).fold(
                onSuccess = { fresh -> updateItem(key) { SuggestionUi(fresh) } },
                onFailure = { e ->
                    updateItem(key) { it.copy(busy = false) }
                    setNotice(e.userMessage())
                },
            )
        }
    }

    fun markCopied(key: String) {
        val current = _state.value as? PanelState.Results ?: return
        val item = current.items.firstOrNull { it.comment.key == key } ?: return
        updateItem(key) { it.copy(copied = true) }
        scope.launch {
            item.comment.historyCommentId?.let { runCatching { history.markCopied(it) } }
            delay(2_000)
            updateItem(key) { it.copy(copied = false) }
        }
    }

    // ------------------------------------------------------------------ internals

    private fun runGeneration(post: ExtractedPost, overrides: GenerationOverrides, previous: PanelState.Results?) {
        job?.cancel()
        if (previous == null) _state.value = PanelState.Generating(post)
        job = scope.launch {
            generateComments(post, overrides).fold(
                onSuccess = { outcome ->
                    _state.value = PanelState.Results(
                        post = post,
                        summary = outcome.analysis.summary,
                        items = outcome.comments.map { SuggestionUi(it) },
                        overrides = overrides,
                    )
                },
                onFailure = { e ->
                    _state.value = previous?.copy(regenerating = false, notice = e.userMessage())
                        ?: PanelState.Failed(post, e.userMessage(), e.errorKind())
                },
            )
        }
    }

    private fun updateItem(key: String, transform: (SuggestionUi) -> SuggestionUi) {
        _state.update { s ->
            if (s is PanelState.Results) {
                s.copy(items = s.items.map { if (it.comment.key == key) transform(it) else it })
            } else s
        }
    }

    private fun setNotice(message: String) {
        _state.update { s -> if (s is PanelState.Results) s.copy(notice = message) else s }
    }
}
