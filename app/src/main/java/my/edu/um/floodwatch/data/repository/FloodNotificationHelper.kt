package my.edu.um.floodwatch.data.repository

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import my.edu.um.floodwatch.MainActivity
import my.edu.um.floodwatch.R
import my.edu.um.floodwatch.domain.model.CampusZone

class FloodNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "um_floodwatch_emergency_alerts"
        private const val CHANNEL_NAME = "UM Subscribed Zone Flood Alerts"
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Real-time flood & road closure push notifications for subscribed UM gates, faculties, and residential colleges."
            enableVibration(true)
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendUnsafeZoneAlert(
        affectedZones: List<CampusZone>,
        safeDetourName: String = "PJ Gate (Jalan Universiti)"
    ): Boolean {
        if (affectedZones.isEmpty() || !hasNotificationPermission()) return false

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val zoneSummary = affectedZones.joinToString(", ") { "${it.shortCode} (${it.waterDepthCm} cm)" }
        val title = "UNSAFE FLOOD ALERT: ${affectedZones.first().name}"
        val body = "Subscribed UM zone(s) flooded: $zoneSummary. Avoid entry and reroute via $safeDetourName."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_flood)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context)
                .notify((System.currentTimeMillis() % 100_000).toInt(), notification)
            true
        }.getOrDefault(false)
    }
}
