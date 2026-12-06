package com.mauridev.mauribarberpro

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
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings

class ProApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (FirebaseRuntime.initialize(this)) {
            initializeFirebaseAndAppCheck()
            configureSharedFirestore()
        }
        createNotificationChannels()
    }

    private fun initializeFirebaseAndAppCheck() {
        try {
            FirebaseApp.initializeApp(this)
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
            Log.w(TAG, "Firebase/AppCheck init warning: ${e.message}")
        }
    }

    private fun configureSharedFirestore() {
        try {
            val dbId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
            db.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firestore cache settings already initialized: ${e.message}")
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val offersChannel = NotificationChannel(
            CHANNEL_BOOKING_OFFERS,
            getString(R.string.pro_channel_offers_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.pro_channel_offers_desc)
            enableVibration(true)
            setShowBadge(true)
        }

        val trackingChannel = NotificationChannel(
            CHANNEL_ACTIVE_TRACKING,
            getString(R.string.pro_channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.pro_channel_tracking_desc)
            setShowBadge(false)
        }

        val paymentsChannel = NotificationChannel(
            CHANNEL_PAYMENTS,
            getString(R.string.pro_channel_payments_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.pro_channel_payments_desc)
        }

        manager.createNotificationChannels(
            listOf(offersChannel, trackingChannel, paymentsChannel)
        )
    }

    companion object {
        private const val TAG = "MauriBarberProApp"
        const val CHANNEL_BOOKING_OFFERS = "pro_booking_offers"
        const val CHANNEL_ACTIVE_TRACKING = "pro_active_tracking"
        const val CHANNEL_PAYMENTS = "pro_payments"
    }
}
