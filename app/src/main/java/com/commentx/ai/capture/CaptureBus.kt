package com.commentx.ai.capture

import com.commentx.ai.domain.model.ExtractedPost
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CaptureEvent {
    data class Success(val post: ExtractedPost) : CaptureEvent
    data class Failure(val message: String) : CaptureEvent
    data object Cancelled : CaptureEvent
}

/** Carries the result of a one-shot capture from [CaptureService] back to the overlay. */
@Singleton
class CaptureBus @Inject constructor() {
    private val _events = MutableSharedFlow<CaptureEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CaptureEvent> = _events.asSharedFlow()
    fun emit(event: CaptureEvent) {
        _events.tryEmit(event)
    }
}
