package com.commentx.ai.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import com.commentx.ai.data.local.AppDatabase
import com.commentx.ai.data.local.CommentEntity
import com.commentx.ai.data.local.HistoryEntity
import com.commentx.ai.data.local.HistoryWithComments
import com.commentx.ai.data.local.TokenCipher
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.BubbleSize
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.HistoryComment
import com.commentx.ai.domain.model.HistoryItem
import com.commentx.ai.domain.model.SavedHistory
import com.commentx.ai.domain.model.ThemeMode
import com.commentx.ai.domain.model.UsageStats
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val store: DataStore<Preferences>,
    private val json: Json,
) : ProfileRepository {
    private val key = stringPreferencesKey("profile_json")

    override val profile: Flow<UserProfile> = store.data.map { prefs ->
        prefs[key]?.let { runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull() } ?: UserProfile()
    }.distinctUntilChanged()

    override suspend fun save(profile: UserProfile) {
        store.edit { it[key] = json.encodeToString(UserProfile.serializer(), profile) }
    }

    override suspend fun clear() {
        store.edit { it.remove(key) }
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val store: DataStore<Preferences>,
    private val cipher: TokenCipher,
) : SettingsRepository {
    private object K {
        val theme = stringPreferencesKey("theme")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val bubbleSize = stringPreferencesKey("bubble_size")
        val bubblePulse = booleanPreferencesKey("bubble_pulse")
        val bubbleRight = booleanPreferencesKey("bubble_right")
        val bubbleY = floatPreferencesKey("bubble_y")
        val saveHistory = booleanPreferencesKey("save_history")
        val sendProfile = booleanPreferencesKey("send_profile")
        val baseUrl = stringPreferencesKey("base_url")
        val token = stringPreferencesKey("token_enc")
    }

    override val settings: Flow<AppSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[K.theme] = s.themeMode.name
            prefs[K.onboarding] = s.onboardingDone
            prefs[K.bubbleSize] = s.bubbleSize.name
            prefs[K.bubblePulse] = s.bubblePulse
            prefs[K.bubbleRight] = s.bubbleOnRight
            prefs[K.bubbleY] = s.bubbleYFraction.coerceIn(0f, 1f)
            prefs[K.saveHistory] = s.saveHistory
            prefs[K.sendProfile] = s.sendProfileDetails
            prefs[K.baseUrl] = s.baseUrlOverride.trim()
            prefs[K.token] = cipher.encrypt(s.accessToken.trim())
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = this[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            onboardingDone = this[K.onboarding] ?: d.onboardingDone,
            bubbleSize = this[K.bubbleSize]?.let { runCatching { BubbleSize.valueOf(it) }.getOrNull() } ?: d.bubbleSize,
            bubblePulse = this[K.bubblePulse] ?: d.bubblePulse,
            bubbleOnRight = this[K.bubbleRight] ?: d.bubbleOnRight,
            bubbleYFraction = this[K.bubbleY] ?: d.bubbleYFraction,
            saveHistory = this[K.saveHistory] ?: d.saveHistory,
            sendProfileDetails = this[K.sendProfile] ?: d.sendProfileDetails,
            baseUrlOverride = this[K.baseUrl] ?: d.baseUrlOverride,
            accessToken = cipher.decrypt(this[K.token].orEmpty()),
        )
    }
}

@Singleton
class HistoryRepositoryImpl @Inject constructor(private val db: AppDatabase) : HistoryRepository {
    private val dao get() = db.historyDao()

    override fun observe(query: String, style: CommentStyle?): Flow<List<HistoryItem>> =
        dao.observe(query.trim(), style?.apiKey.orEmpty()).map { list -> list.map { it.toDomain() } }

    override fun observeRecent(limit: Int): Flow<List<HistoryItem>> =
        dao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    /** Re-evaluates "today" at midnight by re-subscribing whenever the day changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeStats(): Flow<UsageStats> =
        dayStarts().flatMapLatest { since ->
            combine(dao.countPosts(since), dao.countComments(since), dao.countCopied(since)) { p, c, k ->
                UsageStats(p, c, k)
            }
        }

    override suspend fun save(post: ExtractedPost, comments: List<GeneratedComment>): SavedHistory =
        db.withTransaction {
            val now = System.currentTimeMillis()
            val id = dao.insertHistory(
                HistoryEntity(author = post.author, postText = post.text, source = post.source.name, createdAt = now)
            )
            val ids = dao.insertComments(
                comments.map { CommentEntity(historyId = id, style = it.style.apiKey, text = it.text, createdAt = now) }
            )
            SavedHistory(id, ids)
        }

    override suspend fun updateCommentText(commentId: Long, text: String) = dao.updateText(commentId, text)
    override suspend fun markCopied(commentId: Long) = dao.markCopied(commentId, System.currentTimeMillis())
    override suspend fun delete(historyId: Long) = dao.delete(historyId)
    override suspend fun clear() = dao.clear()

    private fun dayStarts(): Flow<Long> = flow {
        while (true) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            emit(cal.timeInMillis)
            val next = cal.apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
            kotlinx.coroutines.delay((next - System.currentTimeMillis()).coerceAtLeast(1_000))
        }
    }.distinctUntilChanged()

    private fun HistoryWithComments.toDomain() = HistoryItem(
        id = history.id,
        author = history.author,
        postText = history.postText,
        createdAt = history.createdAt,
        comments = comments.sortedBy { it.id }.map {
            HistoryComment(it.id, CommentStyle.fromKey(it.style), it.text, it.copiedAt)
        },
    )
}
