package com.commentx.ai.domain.model

import kotlinx.serialization.Serializable

enum class CommentStyle(val label: String, val apiKey: String) {
    PROFESSIONAL("Professional", "professional"),
    TECHNICAL("Technical", "technical"),
    INSIGHTFUL("Insightful", "insightful"),
    CONVERSATIONAL("Conversational", "conversational"),
    QUESTION("Question", "question");

    companion object {
        fun fromKey(key: String): CommentStyle =
            entries.firstOrNull { it.apiKey.equals(key.trim(), ignoreCase = true) } ?: PROFESSIONAL
    }
}

enum class CommentLanguage(val label: String, val apiKey: String) {
    ENGLISH("English", "en"),
    HINDI("हिन्दी", "hi"),
    HINGLISH("Hinglish", "hinglish"),
}

enum class WritingTone(val label: String, val apiKey: String) {
    PROFESSIONAL("Professional", "professional"),
    FRIENDLY("Friendly", "friendly"),
    CONFIDENT("Confident", "confident"),
    HUMBLE("Humble", "humble"),
    ENTHUSIASTIC("Enthusiastic", "enthusiastic"),
    ANALYTICAL("Analytical", "analytical"),
}

enum class ExpertiseLevel(val label: String, val apiKey: String) {
    BEGINNER("Beginner", "beginner"),
    INTERMEDIATE("Intermediate", "intermediate"),
    ADVANCED("Advanced", "advanced"),
    EXPERT("Expert", "expert"),
}

enum class Formality(val label: String, val apiKey: String) {
    CASUAL("Casual", "casual"),
    BALANCED("Balanced", "balanced"),
    FORMAL("Formal", "formal"),
}

enum class CommentLength(val label: String, val apiKey: String) {
    SHORT("Short", "short"),       // 1 sentence
    MEDIUM("Medium", "medium"),    // 2-3 sentences
    LONG("Detailed", "long"),      // up to a short paragraph
}

enum class ThemeMode(val label: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light") }

enum class BubbleSize(val label: String, val dp: Int) {
    SMALL("Small", 48), MEDIUM("Medium", 56), LARGE("Large", 68)
}

enum class AdjustAction(val apiKey: String) {
    REGENERATE("regenerate"), SHORTEN("shorten"), EXPAND("expand"), CHANGE_TONE("change_tone")
}

enum class PostSource { SCREENSHOT, ACCESSIBILITY, MANUAL }

// ---------------------------------------------------------------- profile

@Serializable
data class Project(val name: String, val description: String = "")

@Serializable
data class Experience(val role: String, val company: String = "", val summary: String = "")

@Serializable
data class Education(val degree: String, val institution: String = "")

@Serializable
data class UserProfile(
    val fullName: String = "",
    val headline: String = "",
    val about: String = "",
    val skills: List<String> = emptyList(),
    val programmingLanguages: List<String> = emptyList(),
    val frameworks: List<String> = emptyList(),
    val technologies: List<String> = emptyList(),
    val projects: List<Project> = emptyList(),
    val experience: List<Experience> = emptyList(),
    val education: List<Education> = emptyList(),
    val interests: List<String> = emptyList(),
    val preferredLanguage: CommentLanguage = CommentLanguage.ENGLISH,
    val tone: WritingTone = WritingTone.PROFESSIONAL,
    val expertise: ExpertiseLevel = ExpertiseLevel.INTERMEDIATE,
    val formality: Formality = Formality.BALANCED,
    val commentLength: CommentLength = CommentLength.MEDIUM,
    /** Free text, e.g. "direct, a little dry humour, never uses exclamation marks". */
    val personality: String = "",
) {
    /** 0f..1f, used by the dashboard's profile completion ring. */
    val completion: Float
        get() {
            val checks = listOf(
                fullName.isNotBlank(),
                headline.isNotBlank(),
                about.isNotBlank(),
                skills.size >= 3,
                (programmingLanguages + frameworks + technologies).isNotEmpty(),
                projects.isNotEmpty(),
                experience.isNotEmpty(),
                education.isNotEmpty(),
                interests.isNotEmpty(),
            )
            return checks.count { it } / checks.size.toFloat()
        }
}

// ---------------------------------------------------------------- posts & comments

data class ExtractedPost(
    val author: String,
    val text: String,
    val hashtags: List<String> = emptyList(),
    val techTerms: List<String> = emptyList(),
    val source: PostSource = PostSource.MANUAL,
    /** True when the post ended in "…more", i.e. only part of it was visible. */
    val truncated: Boolean = false,
)

data class PostAnalysis(
    val summary: String = "",
    val topic: String = "",
    val intent: String = "",
    val keywords: List<String> = emptyList(),
)

data class GeneratedComment(
    /** Stable key for UI lists; survives regeneration of the text. */
    val key: String,
    val style: CommentStyle,
    val text: String,
    /** Row id in the history database, if saved. */
    val historyCommentId: Long? = null,
)

data class GenerationPreferences(
    val language: CommentLanguage,
    val tone: WritingTone,
    val expertise: ExpertiseLevel,
    val formality: Formality,
    val length: CommentLength,
    val personality: String,
)

/** Per-request changes made from the panel's "Customize" section. */
data class GenerationOverrides(
    val language: CommentLanguage? = null,
    val tone: WritingTone? = null,
    val length: CommentLength? = null,
)

data class GenerationRequest(
    val post: ExtractedPost,
    /** Null when the user chose not to send profile details. */
    val profile: UserProfile?,
    val preferences: GenerationPreferences,
)

data class AdjustRequest(
    val post: ExtractedPost,
    val profile: UserProfile?,
    val preferences: GenerationPreferences,
    val style: CommentStyle,
    val currentText: String,
    val action: AdjustAction,
    val tone: WritingTone? = null,
)

data class GenerationResult(val analysis: PostAnalysis, val comments: List<GeneratedComment>)

data class GenerationOutcome(
    val historyId: Long?,
    val analysis: PostAnalysis,
    val comments: List<GeneratedComment>,
)

// ---------------------------------------------------------------- history & settings

data class HistoryComment(val id: Long, val style: CommentStyle, val text: String, val copiedAt: Long?)

data class HistoryItem(
    val id: Long,
    val author: String,
    val postText: String,
    val createdAt: Long,
    val comments: List<HistoryComment>,
)

data class UsageStats(val postsToday: Int = 0, val commentsToday: Int = 0, val copiedToday: Int = 0)

data class SavedHistory(val historyId: Long, val commentIds: List<Long>)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val onboardingDone: Boolean = false,
    val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
    val bubblePulse: Boolean = true,
    val bubbleOnRight: Boolean = true,
    val bubbleYFraction: Float = 0.35f,
    val saveHistory: Boolean = true,
    val sendProfileDetails: Boolean = true,
    val baseUrlOverride: String = "",
    val accessToken: String = "",
)
