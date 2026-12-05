package com.commentx.ai.capture

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Invisible trampoline that shows Android's official "Start recording or casting?" consent dialog.
 * Consent is requested every single time the user taps Capture; nothing is remembered or reused.
 */
@AndroidEntryPoint
class CaptureConsentActivity : ComponentActivity() {
    @Inject lateinit var bus: CaptureBus

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ContextCompat.startForegroundService(this, CaptureService.intent(this, result.resultCode, data))
        } else {
            bus.emit(CaptureEvent.Cancelled)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val manager = getSystemService(MediaProjectionManager::class.java)
            consent.launch(manager.createScreenCaptureIntent())
        }
    }
}
