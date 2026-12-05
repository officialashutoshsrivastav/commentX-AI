package com.commentx.ai.domain.usecase

import com.commentx.ai.domain.model.AdjustAction
import com.commentx.ai.domain.model.AdjustRequest
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.CommentRepository
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Regenerate, shorten, expand or re-tone a single suggestion. */
class AdjustCommentUseCase @Inject constructor(
    private val comments: CommentRepository,
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val history: HistoryRepository,
) {
    suspend operator fun invoke(
        post: ExtractedPost,
        comment: GeneratedComment,
        action: AdjustAction,
        tone: WritingTone? = null,
        overrides: GenerationOverrides = GenerationOverrides(),
    ): Result<GeneratedComment> {
        val profile = profiles.profile.first()
        val appSettings = settings.settings.first()
        val request = AdjustRequest(
            post = post.copy(text = post.text.take(MAX_POST_CHARS)),
            profile = if (appSettings.sendProfileDetails) profile else null,
            preferences = profile.toPreferences(overrides),
            style = comment.style,
            currentText = comment.text,
            action = action,
            tone = tone,
        )
        return comments.adjust(request).map { fresh ->
            val text = fresh.text.trim().take(MAX_COMMENT_CHARS)
            val updated = comment.copy(text = text)
            comment.historyCommentId?.let { id -> runCatching { history.updateCommentText(id, text) } }
            updated
        }
    }
}
