package com.icesmash2.superbrowser

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Alerts {

    const val CHANNEL_PROGRESS = "queue_progress"
    const val CHANNEL_CLOSE = "queue_close"
    const val CHANNEL_TEN = "queue_ten"
    const val CHANNEL_THROUGH = "queue_through"
    const val CHANNEL_KEEP_ALIVE = "keep_alive"

    const val EXTRA_TILE = "tile_index"
    const val KEEP_ALIVE_ID = 1

    private val throughPattern = longArrayOf(0, 600, 250, 600, 250, 600, 250, 1200)
    private val closePattern = longArrayOf(0, 400, 200, 400)

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val progress = NotificationChannel(
            CHANNEL_PROGRESS, "Under an hour", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "A tile's estimated wait drops under an hour"
        }

        val close = NotificationChannel(
            CHANNEL_CLOSE, "Under 30 minutes", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "A tile's estimated wait drops under 30 minutes"
            enableVibration(true)
            vibrationPattern = closePattern
        }

        val ten = NotificationChannel(
            CHANNEL_TEN, "10 minutes or less", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "A tile's estimated wait is 10 minutes or less"
            enableVibration(true)
            vibrationPattern = closePattern
        }

        val through = NotificationChannel(
            CHANNEL_THROUGH, "Through the line", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "A tile got through the waiting room"
            enableVibration(true)
            vibrationPattern = throughPattern
            val alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            setSound(
                alarm,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val keepAlive = NotificationChannel(
            CHANNEL_KEEP_ALIVE, "Tiles running", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while tiles are open so Android keeps them running"
            setShowBadge(false)
        }

        nm.createNotificationChannels(listOf(progress, close, ten, through, keepAlive))
    }

    fun openAppIntent(context: Context, tileIndex: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (tileIndex >= 0) putExtra(EXTRA_TILE, tileIndex)
        }
        return PendingIntent.getActivity(
            context,
            1000 + tileIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyTile(context: Context, channel: String, tileIndex: Int, title: String, text: String) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (channel == CHANNEL_THROUGH) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, tileIndex))
        try {
            nm.notify(2000 + tileIndex * 4 + channelOffset(channel), builder.build())
        } catch (e: SecurityException) {
            // Notification permission was turned off.
        }
    }

    private fun channelOffset(channel: String): Int = when (channel) {
        CHANNEL_PROGRESS -> 1
        CHANNEL_CLOSE -> 2
        CHANNEL_TEN -> 3
        else -> 0
    }

    fun vibrate(context: Context, strong: Boolean) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        val pattern = if (strong) throughPattern else closePattern
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    fun playThroughSound(context: Context) {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone.play()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try { ringtone.stop() } catch (_: Exception) { }
            }, 6000)
        } catch (_: Exception) {
        }
    }
}
