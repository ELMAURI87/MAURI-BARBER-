package com.mauridev.mauribarberpro.service

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.mauridev.mauribarberpro.ProApplication
import com.mauridev.mauribarberpro.ProMainActivity
import com.mauridev.mauribarberpro.data.repository.ProRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives real-time FCM push alerts even when MAURI BARBER PRO is in the background or screen-off.
 * Deep-links directly into the incoming booking offer or active job screen.
 */
class ProMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val repo = ProRepository(applicationContext)
        scope.launch {
            repo.registerFcmToken(uid, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val type = message.data["type"].orEmpty()
        val bookingId = message.data["bookingId"]
        val title = message.notification?.title
            ?: message.data["title"]
            ?: if (type == "BOOKING_OFFER") "Nueva solicitud de servicio" else "Mauri Barber Pro"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "Abre la app para ver los detalles de la reserva."

        val channelId = when (type) {
            "PAYMENT" -> ProApplication.CHANNEL_PAYMENTS
            else -> ProApplication.CHANNEL_BOOKING_OFFERS
        }

        val tapIntent = Intent(this, ProMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!bookingId.isNullOrBlank()) {
                putExtra(ProMainActivity.EXTRA_OPEN_BOOKING_ID, bookingId)
            }
            putExtra(ProMainActivity.EXTRA_NOTIFICATION_TYPE, type)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            (bookingId?.hashCode() ?: System.currentTimeMillis().toInt()),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                if (type == "BOOKING_OFFER") NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setCategory(
                if (type == "BOOKING_OFFER") NotificationCompat.CATEGORY_CALL
                else NotificationCompat.CATEGORY_STATUS
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        NotificationManagerCompat.from(this).notify(
            (bookingId?.hashCode() ?: (System.currentTimeMillis() % 10000).toInt()),
            builder.build()
        )
    }
}
