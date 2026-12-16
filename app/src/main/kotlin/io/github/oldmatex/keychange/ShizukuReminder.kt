package io.github.oldmatex.keychange

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * The "Shizuku isn't ready" notification. It has its own notification channel, so whether it makes a sound, vibrates
 * or is silent is decided in Android's own notification settings (Advanced > Notification settings opens them),
 * not by Key Change. It is shown once when the service starts if a button needs Shizuku and it is not ready, and is
 * removed automatically as soon as Shizuku connects.
 */
object ShizukuReminder {
    /** The channel's id; also used to open its settings page. */
    const val CHANNEL_ID = "shizuku_reminder"

    /** Fixed id, so showing it again replaces the old one instead of piling up. */
    private const val NOTIFICATION_ID = 1

    /** Creates the channel if it is missing (safe to call any number of times; Android keeps the user's changes to it). */
    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            // Default importance: the device's own notification sound/vibration applies until the user changes the channel.
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Shizuku reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Tells you when a button setting needs Shizuku and it is not running."
                },
            )
        }
    }

    /** Shows the reminder for [state] (nothing for READY or CONNECTING). */
    fun show(context: Context, state: ShizukuBridge.State) {
        if (state == ShizukuBridge.State.READY || state == ShizukuBridge.State.CONNECTING) {
            cancel(context)
            return
        }
        ensureChannel(context)
        val tap = when (state) {
            ShizukuBridge.State.NOT_INSTALLED ->
                Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
            ShizukuBridge.State.NOT_RUNNING ->
                context.packageManager.getLaunchIntentForPackage(ShizukuBridge.PACKAGE) ?: Intent(context, MainActivity::class.java)
            else -> Intent(context, MainActivity::class.java) // not allowed yet: the app has the Allow button
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(context, 0, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = "${state.text}. Page Up, Page Down and \"Normal, on release\" work as normal presses until it is ready."
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("Key Change: Shizuku needed")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
    }

    /** Removes the notification, if showing. */
    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }
}
