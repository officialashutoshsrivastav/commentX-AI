package com.commentx.ai.data.remote

import com.commentx.ai.domain.model.AdjustRequest
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationPreferences
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.PostAnalysis
import com.commentx.ai.domain.model.UserProfile
import java.util.UUID

/** Keeps every request inside a predictable token budget, whatever the user typed. */
internal object Limits {
    const val POST = 3000
    const val ABOUT = 600
    const val LIST_ITEMS = 25
    const val ITEM = 60
    const val PROJECTS = 6
    const val EXPERIENCE = 5
    const val EDUCATION = 3
    const val TEXT_FIELD = 300
    const val PERSONALITY = 200
}

private fun List<String>.clean(max: Int = Limits.LIST_ITEMS) =
    map { it.trim().take(Limits.ITEM) }.filter { it.isNotEmpty() }.distinct().take(max)

internal fun ExtractedPost.toDto() = PostDto(
    author = author.trim().take(Limits.ITEM),
    text = text.trim().take(Limits.POST),
    hashtags = hashtags.clean(10),
    techTerms = techTerms.clean(12),
)

internal fun UserProfile.toDto() = ProfileDto(
    fullName = fullName.trim().take(Limits.ITEM),
    headline = headline.trim().take(Limits.TEXT_FIELD),
    about = about.trim().take(Limits.ABOUT),
    skills = skills.clean(),
    programmingLanguages = programmingLanguages.clean(),
    frameworks = frameworks.clean(),
    technologies = technologies.clean(),
    projects = projects.take(Limits.PROJECTS).map { ProjectDto(it.name.take(Limits.ITEM), it.description.take(Limits.TEXT_FIELD)) },
    experience = experience.take(Limits.EXPERIENCE)
        .map { ExperienceDto(it.role.take(Limits.ITEM), it.company.take(Limits.ITEM), it.summary.take(Limits.TEXT_FIELD)) },
    education = education.take(Limits.EDUCATION).map { EducationDto(it.degree.take(Limits.ITEM), it.institution.take(Limits.ITEM)) },
    interests = interests.clean(),
)

internal fun GenerationPreferences.toDto() = PreferencesDto(
    language = language.apiKey,
    tone = tone.apiKey,
    expertise = expertise.apiKey,
    formality = formality.apiKey,
    length = length.apiKey,
    personality = personality.trim().take(Limits.PERSONALITY),
)

internal fun GenerationRequest.toDto() = GenerateCommentsRequest(
    post = post.toDto(),
    profile = profile?.toDto(),
    preferences = preferences.toDto(),
    styles = CommentStyle.entries.map { it.apiKey },
)

internal fun AdjustRequest.toDto() = RegenerateCommentRequest(
    post = post.toDto(),
    profile = profile?.toDto(),
    preferences = preferences.toDto(),
    style = style.apiKey,
    action = action.apiKey,
    tone = tone?.apiKey,
    currentComment = currentText.take(1500),
)

internal fun AnalysisDto.toDomain() = PostAnalysis(summary.trim(), topic.trim(), intent.trim(), keywords)

internal fun CommentDto.toDomain() =
    GeneratedComment(key = UUID.randomUUID().toString(), style = CommentStyle.fromKey(style), text = text)
