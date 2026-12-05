package com.commentx.ai.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.commentx.ai.MainActivity
import com.commentx.ai.R

object Notifications {
    const val ID_ASSISTANT = 1001
    const val ID_CAPTURE = 1002
    private const val CH_ASSISTANT = "assistant"
    private const val CH_CAPTURE = "capture"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ASSISTANT, context.getString(R.string.overlay_channel_name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_CAPTURE, context.getString(R.string.capture_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun assistant(context: Context): Notification {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            context, 1,
            Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CH_ASSISTANT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.overlay_notification_title))
            .setContentText(context.getString(R.string.overlay_notification_text))
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.overlay_notification_stop), stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /** Shown for the few hundred milliseconds a capture takes: the visible "screen is being captured" indicator. */
    fun capture(context: Context): Notification =
        NotificationCompat.Builder(context, CH_CAPTURE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.capture_notification_title))
            .setContentText(context.getString(R.string.capture_notification_text))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
}
