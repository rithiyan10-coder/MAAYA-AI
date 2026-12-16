package com.maaya.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "MAAYA reminder"
        val channelId = "maaya_reminders"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "MAAYA reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val openApp = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context,
            intent.getIntExtra("reminderId", 0),
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = android.app.Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MAAYA Reminder")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        manager.notify(intent.getIntExtra("reminderId", 0), notification)
    }
}
