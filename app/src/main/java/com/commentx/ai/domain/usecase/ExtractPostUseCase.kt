package com.commentx.ai.domain.usecase

import android.graphics.Bitmap
import com.commentx.ai.core.AppException
import com.commentx.ai.core.ErrorKind
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.parser.OcrLine
import com.commentx.ai.domain.parser.PostParser
import com.commentx.ai.domain.repository.ScreenTextRecognizer
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class ExtractPostUseCase @Inject constructor(private val recognizer: ScreenTextRecognizer) {

    /** OCR runs on-device (ML Kit, bundled model). The bitmap is never uploaded. */
    suspend fun fromBitmap(bitmap: Bitmap): Result<ExtractedPost> = try {
        val lines = recognizer.recognize(bitmap)
        fromLines(lines, bitmap.height, PostSource.SCREENSHOT)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AppException(ErrorKind.UNKNOWN, "Text recognition failed. You can paste the post text instead.", e))
    }

    fun fromLines(lines: List<OcrLine>, screenHeight: Int, source: PostSource): Result<ExtractedPost> {
        val post = PostParser.parse(lines, screenHeight, source)
        return if (post.text.isBlank()) {
            Result.failure(
                AppException(
                    ErrorKind.INVALID,
                    "I couldn't find any post text. Make sure a LinkedIn post is on screen (some screens block screenshots), or paste the text instead.",
                )
            )
        } else Result.success(post)
    }
}
