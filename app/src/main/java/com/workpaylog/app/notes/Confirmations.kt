package com.workpaylog.app.notes

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.workpaylog.app.MainActivity
import com.workpaylog.app.R

/** The "saved and note updated" notification. */
class Confirmations(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Log confirmations")
                .setDescription("Tells you when a day is saved and its note is updated")
                .build(),
        )
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() covers the Android 13+ permission
    fun show(title: String, text: String) {
        if (!manager.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        fun base() = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
        val notification = base()
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            // Keeps the amount off the lock screen when the phone hides private content.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(base().build())
            .build()
        manager.notify(ID, notification)
    }

    private companion object {
        const val CHANNEL = "confirmations"
        const val ID = 1
    }
}
