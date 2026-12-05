package com.commentx.ai.domain.usecase

import com.commentx.ai.core.AppException
import com.commentx.ai.core.ErrorKind
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationOutcome
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.GenerationPreferences
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.repository.CommentRepository
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

const val MIN_POST_CHARS = 20
const val MAX_POST_CHARS = 3000          // sensible token ceiling for one request
const val MAX_COMMENT_CHARS = 1250       // LinkedIn's own comment limit

/** Builds the per-request preferences from the saved profile plus any one-off overrides. */
internal fun UserProfile.toPreferences(overrides: GenerationOverrides = GenerationOverrides()) =
    GenerationPreferences(
        language = overrides.language ?: preferredLanguage,
        tone = overrides.tone ?: tone,
        expertise = expertise,
        formality = formality,
        length = overrides.length ?: commentLength,
        personality = personality,
    )

class GenerateCommentsUseCase @Inject constructor(
    private val comments: CommentRepository,
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val history: HistoryRepository,
) {
    suspend operator fun invoke(
        post: ExtractedPost,
        overrides: GenerationOverrides = GenerationOverrides(),
    ): Result<GenerationOutcome> {
        val clean = post.copy(text = post.text.trim().take(MAX_POST_CHARS), author = post.author.trim())
        if (clean.text.length < MIN_POST_CHARS) {
            return Result.failure(
                AppException(ErrorKind.INVALID, "That post is too short to comment on meaningfully. Add more of the text and try again.")
            )
        }

        val profile = profiles.profile.first()
        val appSettings = settings.settings.first()
        val request = GenerationRequest(
            post = clean,
            profile = if (appSettings.sendProfileDetails) profile else null,
            preferences = profile.toPreferences(overrides),
        )

        val result = comments.generate(request).getOrElse { return Result.failure(it) }

        val usable = result.comments
            .map { it.copy(text = it.text.trim().take(MAX_COMMENT_CHARS)) }
            .filter { it.text.isNotBlank() }
            .distinctBy { it.text.lowercase() }
        if (usable.isEmpty()) {
            return Result.failure(AppException(ErrorKind.SERVER, "The AI didn't return any usable comments. Please try again."))
        }

        var historyId: Long? = null
        var finalComments: List<GeneratedComment> = usable
        if (appSettings.saveHistory) {
            runCatching { history.save(clean, usable) }.onSuccess { saved ->
                historyId = saved.historyId
                finalComments = usable.mapIndexed { i, c -> c.copy(historyCommentId = saved.commentIds.getOrNull(i)) }
            } // history is a convenience: a storage error must never hide freshly generated comments
        }
        return Result.success(GenerationOutcome(historyId, result.analysis, finalComments))
    }
}
