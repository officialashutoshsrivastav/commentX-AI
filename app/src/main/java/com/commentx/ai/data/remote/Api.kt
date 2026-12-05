package com.commentx.ai.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

// ------------------------------------------------------------------ wire format
// Mirrors the FastAPI contract: POST /api/v1/generate-comments and /api/v1/regenerate-comment.
// The user's profile travels with each request (nothing is stored server-side), and screenshots
// are never sent: only the reviewed post text.

@Serializable
data class PostDto(
    val author: String = "",
    val text: String,
    val hashtags: List<String> = emptyList(),
    val techTerms: List<String> = emptyList(),
)

@Serializable
data class ProjectDto(val name: String, val description: String = "")

@Serializable
data class ExperienceDto(val role: String, val company: String = "", val summary: String = "")

@Serializable
data class EducationDto(val degree: String, val institution: String = "")

@Serializable
data class ProfileDto(
    val fullName: String = "",
    val headline: String = "",
    val about: String = "",
    val skills: List<String> = emptyList(),
    val programmingLanguages: List<String> = emptyList(),
    val frameworks: List<String> = emptyList(),
    val technologies: List<String> = emptyList(),
    val projects: List<ProjectDto> = emptyList(),
    val experience: List<ExperienceDto> = emptyList(),
    val education: List<EducationDto> = emptyList(),
    val interests: List<String> = emptyList(),
)

@Serializable
data class PreferencesDto(
    val language: String,
    val tone: String,
    val expertise: String,
    val formality: String,
    val length: String,
    val personality: String = "",
)

@Serializable
data class GenerateCommentsRequest(
    val post: PostDto,
    val profile: ProfileDto? = null,
    val preferences: PreferencesDto,
    val styles: List<String>,
    /** Hard rules the backend must put in its system prompt. */
    val rules: List<String> = GUARDRAILS,
)

@Serializable
data class RegenerateCommentRequest(
    val post: PostDto,
    val profile: ProfileDto? = null,
    val preferences: PreferencesDto,
    val style: String,
    val action: String,
    val tone: String? = null,
    val currentComment: String,
    val rules: List<String> = GUARDRAILS,
)

@Serializable
data class CommentDto(val style: String, val text: String)

@Serializable
data class AnalysisDto(
    val summary: String = "",
    val topic: String = "",
    val intent: String = "",
    val keywords: List<String> = emptyList(),
)

@Serializable
data class GenerateCommentsResponse(
    val analysis: AnalysisDto = AnalysisDto(),
    val comments: List<CommentDto> = emptyList(),
)

@Serializable
data class RegenerateCommentResponse(val comment: CommentDto)

val GUARDRAILS = listOf(
    "Write as the user, in first person, so it sounds human-written.",
    "Never claim experience, skills, employers or projects that are not in the profile.",
    "Never invent facts, statistics, quotes or links.",
    "Avoid generic AI phrases and unnecessary praise; do not repeat the post.",
    "Add a concrete point of value; keep it concise and suitable for LinkedIn (max 1250 characters).",
)

interface CommentApi {
    @POST("api/v1/generate-comments")
    suspend fun generate(@Body body: GenerateCommentsRequest): GenerateCommentsResponse

    @POST("api/v1/regenerate-comment")
    suspend fun regenerate(@Body body: RegenerateCommentRequest): RegenerateCommentResponse
}
