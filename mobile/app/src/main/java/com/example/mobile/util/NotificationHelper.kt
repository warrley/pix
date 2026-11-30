package com.example.mobile.util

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
import com.example.mobile.MainActivity
import com.example.mobile.R
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AppNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val type: String = "general"
)

object NotificationHelper {
    const val CHANNEL_ID = "pix_transactions_channel"
    private const val CHANNEL_NAME = "Transações Pix"
    private const val CHANNEL_DESC = "Notificações instantâneas de transferências Pix enviadas e recebidas"
    private const val PREFS_NAME = "pix_notification_prefs"
    private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    private const val KEY_NOTIFICATION_LIST = "notification_history_json"
    private const val MAX_STORED_NOTIFICATIONS = 30

    fun getNotifications(context: Context): List<AppNotificationItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_NOTIFICATION_LIST, null) ?: return emptyList()
        return runCatching {
            Json.decodeFromString<List<AppNotificationItem>>(raw)
        }.getOrDefault(emptyList())
    }

    fun addNotification(context: Context, item: AppNotificationItem) {
        val current = getNotifications(context).toMutableList()
        current.add(0, item)
        val trimmed = current.take(MAX_STORED_NOTIFICATIONS)
        val json = Json.encodeToString(trimmed)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_NOTIFICATION_LIST, json).apply()
    }

    fun clearNotifications(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_NOTIFICATION_LIST).apply()
    }

    private val notificationIdCounter = AtomicInteger(1000)

    fun areNotificationsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
    }

    fun setNotificationsEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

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

    fun notifyPixSent(
        context: Context,
        amountBrl: String,
        receiverName: String,
        e2eId: String? = null
    ) {
        val title = "Pix enviado com sucesso!"
        val content = "Transferência de $amountBrl para $receiverName foi concluída."
        val bigText = if (!e2eId.isNullOrBlank()) {
            "$content\nID da transação: $e2eId"
        } else {
            content
        }
        showNotification(context, title, content, bigText, "sent")
    }

    fun notifyPixReceived(
        context: Context,
        amountBrl: String,
        senderName: String
    ) {
        val title = "Pix recebido!"
        val content = "Você recebeu $amountBrl de $senderName na sua conta."
        showNotification(context, title, content, content, "received")
    }

    fun notifyPixRefunded(
        context: Context,
        amountBrl: String,
        counterpartyName: String? = null
    ) {
        val title = "Estorno de Pix confirmado"
        val content = if (!counterpartyName.isNullOrBlank()) {
            "O estorno de $amountBrl referente a $counterpartyName foi processado."
        } else {
            "O estorno no valor de $amountBrl foi concluído com sucesso."
        }
        showNotification(context, title, content, content, "refund")
    }

    fun notifyAccountFraudBlocked(
        context: Context,
        accountNumber: String
    ) {
        val title = "Alerta de Segurança RuBank"
        val content = "A conta $accountNumber foi bloqueada preventivamente por suspeita de fraude."
        showNotification(context, title, content, content, "security")
    }

    private fun showNotification(
        context: Context,
        title: String,
        contentText: String,
        bigText: String,
        type: String = "general"
    ) {
        // Record in internal app history regardless of system push settings
        addNotification(
            context,
            AppNotificationItem(
                id = UUID.randomUUID().toString(),
                title = title,
                message = contentText,
                type = type
            )
        )

        if (!areNotificationsEnabled(context)) {
            return
        }

        createNotificationChannel(context)

        if (!hasNotificationPermission(context)) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationIdCounter.incrementAndGet(), notification)
        } catch (_: SecurityException) {
            // Permission denied at runtime
        }
    }
}
