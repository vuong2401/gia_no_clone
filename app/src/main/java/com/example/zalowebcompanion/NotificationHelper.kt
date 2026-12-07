package com.example.zalowebcompanion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {
    const val CHANNEL_SERVICE_ID = "zalo_web_service"
    const val CHANNEL_MESSAGE_ID = "zalo_web_messages"
    const val SERVICE_NOTIFICATION_ID = 1001

    private val messageIdCounter = AtomicInteger(2000)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE_ID,
                "Dịch vụ chạy ngầm Gia Nô",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Giữ kết nối để nhận thông báo tin nhắn mới"
                setShowBadge(false)
            }

            val messageChannel = NotificationChannel(
                CHANNEL_MESSAGE_ID,
                "Tin nhắn Gia Nô",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Thông báo khi có tin nhắn mới"
                enableVibration(true)
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(messageChannel)
        }
    }

    fun buildServiceNotification(context: Context): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

        return NotificationCompat.Builder(context, CHANNEL_SERVICE_ID)
            .setSmallIcon(R.drawable.ic_stat_giano)
            .setLargeIcon(largeIcon)
            .setColor(0xFF0068FF.toInt())
            .setContentTitle("Gia Nô đang chạy ngầm")
            .setContentText("Đang lắng nghe tin nhắn mới...")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showMessageNotification(context: Context, title: String, body: String) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        val safeTitle = title.ifBlank { "Gia Nô" }
        val safeBody = body.ifBlank { "Bạn có tin nhắn mới" }

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGE_ID)
            .setSmallIcon(R.drawable.ic_stat_giano)
            .setLargeIcon(largeIcon)
            .setColor(0xFF0068FF.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(messageIdCounter.incrementAndGet(), notification)
    }
}
