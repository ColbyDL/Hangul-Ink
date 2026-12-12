package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

const val STUDY_REMINDER_CHANNEL_ID = "hangul_study_reminders"
private const val STUDY_REMINDER_REQUEST_CODE = 4401
private const val STUDY_REMINDER_NOTIFICATION_ID = 4401
private const val EXTRA_TITLE = "extra_reminder_title"
private const val EXTRA_BODY = "extra_reminder_body"

class StudyReminderScheduler(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(STUDY_REMINDER_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    STUDY_REMINDER_CHANNEL_ID,
                    "Study Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies you when your next Hangul Ink review session or new cards are ready."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleReminder(
        triggerAtMillis: Long,
        title: String = "Hangul Ink — Time to Study",
        body: String = "Your next Hangul review session is ready."
    ) {
        val now = System.currentTimeMillis()
        if (triggerAtMillis <= now + 5_000L) {
            cancelReminder()
            return
        }

        ensureChannel()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, title, body)

        // Play-policy-compliant Doze-friendly alarm without requiring SCHEDULE_EXACT_ALARM
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    fun cancelReminder() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildPendingIntent(context, "", "")
        alarmManager?.cancel(pendingIntent)
        NotificationManagerCompat.from(context).cancel(STUDY_REMINDER_NOTIFICATION_ID)
    }

    companion object {
        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        internal fun buildPendingIntent(
            context: Context,
            title: String,
            body: String
        ): PendingIntent {
            val intent = Intent(context, StudyReminderReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(
                context,
                STUDY_REMINDER_REQUEST_CODE,
                intent,
                flags
            )
        }
    }
}

class StudyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!StudyReminderScheduler.hasNotificationPermission(context)) return

        StudyReminderScheduler(context).ensureChannel()

        val title = intent.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Hangul Ink — Time to Study"
        val body = intent.getStringExtra(EXTRA_BODY)
            ?.takeIf { it.isNotBlank() }
            ?: "Your next Hangul review session is ready."

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            STUDY_REMINDER_REQUEST_CODE + 1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, STUDY_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(STUDY_REMINDER_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked right before delivery
        }
    }
}
