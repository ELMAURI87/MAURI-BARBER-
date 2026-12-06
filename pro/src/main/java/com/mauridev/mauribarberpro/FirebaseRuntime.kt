package com.mauridev.mauribarberpro

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/** Estado de la configuración Firebase inyectada en la variante instalada. */
object FirebaseRuntime {
    @Volatile
    var isConfigured: Boolean = false
        private set

    fun initialize(applicationContext: Context): Boolean {
        return try {
            val app = FirebaseApp.getApps(applicationContext).firstOrNull()
                ?: FirebaseApp.initializeApp(applicationContext)
            isConfigured = app != null
            if (!isConfigured) {
                Log.e(TAG, "Firebase no está configurado: falta google-services.json para esta aplicación Android")
            }
            isConfigured
        } catch (error: Exception) {
            isConfigured = false
            Log.e(TAG, "No se pudo inicializar Firebase", error)
            false
        }
    }

    private const val TAG = "FirebaseRuntime"
}
