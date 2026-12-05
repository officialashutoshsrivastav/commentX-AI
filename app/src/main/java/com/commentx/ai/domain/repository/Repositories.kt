package com.commentx.ai.domain.repository

import android.graphics.Bitmap
import com.commentx.ai.domain.model.AdjustRequest
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.GenerationResult
import com.commentx.ai.domain.model.HistoryItem
import com.commentx.ai.domain.model.SavedHistory
import com.commentx.ai.domain.model.UsageStats
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.parser.OcrLine
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    val profile: Flow<UserProfile>
    suspend fun save(profile: UserProfile)
    suspend fun clear()
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}

/** Talks to the backend. All AI calls go through the backend; no API key lives in the APK. */
interface CommentRepository {
    suspend fun generate(request: GenerationRequest): Result<GenerationResult>
    suspend fun adjust(request: AdjustRequest): Result<GeneratedComment>
}

interface HistoryRepository {
    fun observe(query: String, style: CommentStyle?): Flow<List<HistoryItem>>
    fun observeRecent(limit: Int): Flow<List<HistoryItem>>
    fun observeStats(): Flow<UsageStats>
    suspend fun save(post: ExtractedPost, comments: List<GeneratedComment>): SavedHistory
    suspend fun updateCommentText(commentId: Long, text: String)
    suspend fun markCopied(commentId: Long)
    suspend fun delete(historyId: Long)
    suspend fun clear()
}

/** On-device OCR. */
interface ScreenTextRecognizer {
    suspend fun recognize(bitmap: Bitmap): List<OcrLine>
}
