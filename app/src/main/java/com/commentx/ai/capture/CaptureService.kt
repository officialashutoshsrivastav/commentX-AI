package com.commentx.ai.capture

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.commentx.ai.core.AppException
import com.commentx.ai.core.realScreenSize
import com.commentx.ai.domain.usecase.ExtractPostUseCase
import com.commentx.ai.overlay.Notifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

/**
 * Takes ONE screenshot per user consent, OCRs it on-device, publishes the extracted post and stops.
 * There is no continuous capture, no stored image, and no network access with the bitmap.
 *
 * Android 14+ requires: foreground service of type mediaProjection started before the projection
 * is used, and a registered MediaProjection.Callback before createVirtualDisplay().
 */
@AndroidEntryPoint
class CaptureService : Service() {
    @Inject lateinit var bus: CaptureBus
    @Inject lateinit var extract: ExtractPostUseCase

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.ensureChannels(this)
        ServiceCompat.startForeground(
            this, Notifications.ID_CAPTURE, Notifications.capture(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        if (started) return START_NOT_STICKY
        started = true

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        if (data == null) {
            bus.emit(CaptureEvent.Failure("Screen capture permission was not received. Please try again."))
            stopSelf()
            return START_NOT_STICKY
        }

        scope.launch {
            try {
                val bitmap = captureOnce(resultCode, data)
                try {
                    extract.fromBitmap(bitmap).fold(
                        onSuccess = { bus.emit(CaptureEvent.Success(it)) },
                        onFailure = { bus.emit(CaptureEvent.Failure((it as? AppException)?.message ?: "Couldn't read the screen.")) },
                    )
                } finally {
                    bitmap.recycle()
                }
            } catch (e: TimeoutCancellationException) {
                bus.emit(CaptureEvent.Failure("The screen didn't produce an image in time. Please try again or paste the text."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                bus.emit(CaptureEvent.Failure("Couldn't capture the screen. You can paste the post text instead."))
            } finally {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun captureOnce(resultCode: Int, data: Intent): Bitmap {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("MediaProjection unavailable")
        val handler = Handler(Looper.getMainLooper())
        var reader: ImageReader? = null
        var display: android.hardware.display.VirtualDisplay? = null
        try {
            // Mandatory on Android 14+ before createVirtualDisplay().
            projection.registerCallback(object : MediaProjection.Callback() {}, handler)

            val size = realScreenSize()
            val w = size.width
            val h = size.height
            val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            reader = r
            display = projection.createVirtualDisplay(
                "commentx-capture", w, h, resources.configuration.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler,
            )

            // Let the consent dialog finish dismissing and the overlay finish hiding.
            delay(SETTLE_MS)
            return withTimeout(CAPTURE_TIMEOUT_MS) {
                var image: Image? = r.acquireLatestImage()
                while (image == null) {
                    delay(80)
                    image = r.acquireLatestImage()
                }
                try {
                    image.toBitmap(w, h)
                } finally {
                    image.close()
                }
            }
        } finally {
            display?.release()
            reader?.close()
            projection.stop()
        }
    }

    private fun Image.toBitmap(width: Int, height: Int): Bitmap {
        val plane = planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * width
        val padded = Bitmap.createBitmap(width + rowPadding / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(plane.buffer)
        if (rowPadding == 0) return padded
        return Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "data"
        private const val SETTLE_MS = 650L
        private const val CAPTURE_TIMEOUT_MS = 4_000L

        fun intent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, CaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
    }
}
