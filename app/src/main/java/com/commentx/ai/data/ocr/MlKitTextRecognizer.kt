package com.commentx.ai.data.ocr

import android.graphics.Bitmap
import com.commentx.ai.domain.parser.OcrLine
import com.commentx.ai.domain.repository.ScreenTextRecognizer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Bundled (offline) ML Kit Latin text recognizer. Runs entirely on-device. */
@Singleton
class MlKitTextRecognizer @Inject constructor() : ScreenTextRecognizer {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun recognize(bitmap: Bitmap): List<OcrLine> = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                cont.resume(
                    text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                        line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.right, it.bottom) }
                    }
                )
            }
            .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
    }
}
