package com.commentx.ai.data.repository

import com.commentx.ai.data.remote.CommentApi
import com.commentx.ai.data.remote.safeApiCall
import com.commentx.ai.data.remote.toDomain
import com.commentx.ai.data.remote.toDto
import com.commentx.ai.domain.model.AdjustRequest
import com.commentx.ai.domain.model.GeneratedComment
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.GenerationResult
import com.commentx.ai.domain.repository.CommentRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommentRepositoryImpl @Inject constructor(private val api: CommentApi) : CommentRepository {

    override suspend fun generate(request: GenerationRequest): Result<GenerationResult> = safeApiCall {
        val response = api.generate(request.toDto())
        GenerationResult(response.analysis.toDomain(), response.comments.map { it.toDomain() })
    }

    override suspend fun adjust(request: AdjustRequest): Result<GeneratedComment> = safeApiCall {
        api.regenerate(request.toDto()).comment.toDomain()
    }
}
