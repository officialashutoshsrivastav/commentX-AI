package com.commentx.ai

import com.commentx.ai.core.AppException
import com.commentx.ai.core.ErrorKind
import com.commentx.ai.domain.model.AdjustRequest
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.GenerationResult
import com.commentx.ai.domain.model.HistoryItem
import com.commentx.ai.domain.model.PostAnalysis
import com.commentx.ai.domain.model.SavedHistory
import com.commentx.ai.domain.model.UsageStats
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.CommentRepository
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import com.commentx.ai.domain.usecase.GenerateCommentsUseCase
import com.commentx.ai.domain.usecase.MAX_COMMENT_CHARS
import com.commentx.ai.domain.usecase.MAX_POST_CHARS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeComments(var result: Result<GenerationResult>) : CommentRepository {
    var last: GenerationRequest? = null
    override suspend fun generate(request: GenerationRequest): Result<GenerationResult> {
        last = request
        return result
    }
    override suspend fun adjust(request: AdjustRequest): Result<GeneratedComment> = error("unused")
}

private class FakeProfiles(profile: UserProfile) : ProfileRepository {
    override val profile = MutableStateFlow(profile)
    override suspend fun save(profile: UserProfile) { this.profile.value = profile }
    override suspend fun clear() { profile.value = UserProfile() }
}

private class FakeSettings(s: AppSettings) : SettingsRepository {
    override val settings = MutableStateFlow(s)
    override suspend fun update(transform: (AppSettings) -> AppSettings) { settings.value = transform(settings.value) }
}

private class FakeHistory(private val failSave: Boolean = false) : HistoryRepository {
    var saved = 0
    override fun observe(query: String, style: CommentStyle?): Flow<List<HistoryItem>> = flowOf(emptyList())
    override fun observeRecent(limit: Int): Flow<List<HistoryItem>> = flowOf(emptyList())
    override fun observeStats(): Flow<UsageStats> = flowOf(UsageStats())
    override suspend fun save(post: ExtractedPost, comments: List<GeneratedComment>): SavedHistory {
        if (failSave) error("disk full")
        saved++
        return SavedHistory(7, comments.indices.map { 100L + it })
    }
    override suspend fun updateCommentText(commentId: Long, text: String) = Unit
    override suspend fun markCopied(commentId: Long) = Unit
    override suspend fun delete(historyId: Long) = Unit
    override suspend fun clear() = Unit
}

class GenerateCommentsUseCaseTest {
    private val post = ExtractedPost("Priya", "We cut our startup time from 4.1s to 1.8s by deferring init.")
    private val profile = UserProfile(fullName = "Ashutosh", skills = listOf("Kotlin"), tone = WritingTone.HUMBLE)

    private fun comment(style: CommentStyle, text: String) = GeneratedComment(style.apiKey + text.hashCode(), style, text)
    private fun ok(vararg c: GeneratedComment) = Result.success(GenerationResult(PostAnalysis(summary = "perf"), c.toList()))

    private fun useCase(
        comments: FakeComments,
        history: FakeHistory = FakeHistory(),
        settings: AppSettings = AppSettings(),
    ) = GenerateCommentsUseCase(comments, FakeProfiles(profile), FakeSettings(settings), history)

    @Test fun `rejects posts that are too short without calling the backend`() = runTest {
        val repo = FakeComments(ok())
        val r = useCase(repo)(post.copy(text = "hi"))
        assertEquals(ErrorKind.INVALID, (r.exceptionOrNull() as AppException).kind)
        assertNull(repo.last)
    }

    @Test fun `truncates long posts to the token budget`() = runTest {
        val repo = FakeComments(ok(comment(CommentStyle.PROFESSIONAL, "Nice.")))
        useCase(repo)(post.copy(text = "x".repeat(MAX_POST_CHARS + 500)))
        assertEquals(MAX_POST_CHARS, repo.last!!.post.text.length)
    }

    @Test fun `success saves history and attaches row ids`() = runTest {
        val history = FakeHistory()
        val repo = FakeComments(ok(comment(CommentStyle.TECHNICAL, "One"), comment(CommentStyle.QUESTION, "Two")))
        val outcome = useCase(repo, history)(post).getOrThrow()
        assertEquals(7L, outcome.historyId)
        assertEquals(listOf(100L, 101L), outcome.comments.map { it.historyCommentId })
        assertEquals(1, history.saved)
    }

    @Test fun `history is not written when the user turned it off`() = runTest {
        val history = FakeHistory()
        val repo = FakeComments(ok(comment(CommentStyle.TECHNICAL, "One")))
        val outcome = useCase(repo, history, AppSettings(saveHistory = false))(post).getOrThrow()
        assertEquals(0, history.saved)
        assertNull(outcome.historyId)
    }

    @Test fun `a storage failure never hides generated comments`() = runTest {
        val repo = FakeComments(ok(comment(CommentStyle.TECHNICAL, "One")))
        val outcome = useCase(repo, FakeHistory(failSave = true))(post).getOrThrow()
        assertEquals(1, outcome.comments.size)
        assertNull(outcome.historyId)
    }

    @Test fun `network failure is surfaced and nothing is saved`() = runTest {
        val history = FakeHistory()
        val failure = Result.failure<GenerationResult>(AppException(ErrorKind.NETWORK, "No connection."))
        val r = useCase(FakeComments(failure), history)(post)
        assertEquals(ErrorKind.NETWORK, (r.exceptionOrNull() as AppException).kind)
        assertEquals(0, history.saved)
    }

    @Test fun `blank duplicate and oversized comments are cleaned`() = runTest {
        val repo = FakeComments(
            ok(
                comment(CommentStyle.PROFESSIONAL, "   "),
                comment(CommentStyle.TECHNICAL, "Same"),
                comment(CommentStyle.INSIGHTFUL, "same"),
                comment(CommentStyle.CONVERSATIONAL, "y".repeat(MAX_COMMENT_CHARS + 200)),
            )
        )
        val comments = useCase(repo)(post).getOrThrow().comments
        assertEquals(2, comments.size)
        assertEquals(MAX_COMMENT_CHARS, comments.last().text.length)
    }

    @Test fun `empty backend answer becomes an error`() = runTest {
        val r = useCase(FakeComments(ok()))(post)
        assertEquals(ErrorKind.SERVER, (r.exceptionOrNull() as AppException).kind)
    }

    @Test fun `profile is withheld when sending profile details is off`() = runTest {
        val repo = FakeComments(ok(comment(CommentStyle.TECHNICAL, "One")))
        useCase(repo, settings = AppSettings(sendProfileDetails = false))(post)
        assertNull(repo.last!!.profile)
        // tone/length preferences still apply
        assertEquals(WritingTone.HUMBLE, repo.last!!.preferences.tone)
    }

    @Test fun `overrides beat profile defaults`() = runTest {
        val repo = FakeComments(ok(comment(CommentStyle.TECHNICAL, "One")))
        useCase(repo)(post, GenerationOverrides(language = CommentLanguage.HINGLISH, tone = WritingTone.CONFIDENT))
        assertEquals(CommentLanguage.HINGLISH, repo.last!!.preferences.language)
        assertEquals(WritingTone.CONFIDENT, repo.last!!.preferences.tone)
        assertTrue(repo.last!!.profile != null)
    }
}
