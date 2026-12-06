package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class MauriBarberApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (FirebaseRuntime.initialize(this)) {
            initFirebaseAndAppCheck()
            initFirestoreOfflinePersistence()
        }
        createNotificationChannels()
    }

    private fun initFirebaseAndAppCheck() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) FirebaseApp.initializeApp(this)
            val appCheck = FirebaseAppCheck.getInstance()
            if (BuildConfig.DEBUG) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            } else {
                appCheck.installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase/App Check initialization skipped: ${e.message}")
        }
    }

    private fun initFirestoreOfflinePersistence() {
        try {
            val databaseId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                .build()
            db.firestoreSettings = settings
        } catch (e: Exception) {
            Log.w(TAG, "Firestore persistence configuration note: ${e.message}")
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val bookingsChannel = NotificationChannel(
                CHANNEL_BOOKINGS,
                "Reservas y seguimiento",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos cuando un barbero acepta, sale en camino, llega o completa tu servicio."
            }
            val paymentsChannel = NotificationChannel(
                CHANNEL_PAYMENTS,
                "Pagos y recibos",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Confirmaciones de cobro en efectivo y recibos de tus citas."
            }
            manager.createNotificationChannel(bookingsChannel)
            manager.createNotificationChannel(paymentsChannel)
        }
    }

    companion object {
        private const val TAG = "MauriBarberApp"
        const val CHANNEL_BOOKINGS = "mauri_barber_bookings"
        const val CHANNEL_PAYMENTS = "mauri_barber_payments"

        fun isRealMapsApiKey(key: String = BuildConfig.MAPS_API_KEY): Boolean =
            key.isNotBlank() &&
                key != "MY_GOOGLE_MAPS_API_KEY" &&
                !key.startsWith("MY_")
    }
}
