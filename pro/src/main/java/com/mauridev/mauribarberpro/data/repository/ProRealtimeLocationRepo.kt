package com.mauridev.mauribarberpro.data.repository

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.mauridev.mauribarberpro.BuildConfig
import com.mauridev.mauribarberpro.data.model.CustomerLiveCoord
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ProRealtimeLocationRepo {

    private val rtdb: FirebaseDatabase? by lazy {
        runCatching {
            val url = BuildConfig.FIREBASE_RTDB_URL.trim()
            if (url.startsWith("https://")) FirebaseDatabase.getInstance(url)
            else FirebaseDatabase.getInstance()
        }.getOrElse {
            Log.w(TAG, "RTDB unavailable: ${it.message}")
            null
        }
    }

    /**
     * Binds Firebase Realtime Database `.info/connected` presence with server-side `onDisconnect()`.
     * On clean or sudden drop, the backend `onPresenceStatusChanged` trigger marks the barber offline
     * after heartbeat expiry and cleans up `/barberLocations/{uid}`.
     */
    fun bindBarberPresence(uid: String): () -> Unit {
        val db = rtdb ?: return {}
        val connectedRef = db.getReference(".info/connected")
        val presenceRef = db.getReference("presence").child(uid)
        val locationRef = db.getReference("barberLocations").child(uid)

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                if (!connected) return
                presenceRef.onDisconnect().setValue(
                    mapOf(
                        "state" to "offline",
                        "role" to "BARBER",
                        "lastSeen" to ServerValue.TIMESTAMP
                    )
                )
                // Remove public discovery node if connection drops permanently
                locationRef.onDisconnect().removeValue()
                presenceRef.setValue(
                    mapOf(
                        "state" to "online",
                        "role" to "BARBER",
                        "lastSeen" to ServerValue.TIMESTAMP
                    )
                )
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Presence cancelled: ${error.message}")
            }
        }
        connectedRef.addValueEventListener(listener)

        val detach: () -> Unit = {
            connectedRef.removeEventListener(listener)
        }
        return detach
    }

    suspend fun publishBarberLocation(
        uid: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        speedMps: Float,
        heading: Float,
        available: Boolean,
        maxRadiusKm: Double,
        serviceModes: List<String>,
        serviceIds: List<String>,
        activeBookingId: String? = null
    ): Result<Long> = runCatching {
        val db = rtdb ?: error("Realtime Database no configurada.")
        val nowMs = System.currentTimeMillis()
        val payload = hashMapOf<String, Any>(
            "lat" to lat,
            "lng" to lng,
            "geohash" to ProDomainLogic.encodeGeohash(lat, lng, 7),
            "accuracyMeters" to accuracyMeters.toDouble().coerceIn(0.0, 5000.0),
            "speedMps" to speedMps.toDouble().coerceIn(0.0, 100.0),
            "heading" to heading.toDouble().coerceIn(0.0, 360.0),
            "online" to true,
            "available" to available,
            "approvalStatus" to "APPROVED",
            "maxRadiusKm" to maxRadiusKm.coerceIn(1.0, 50.0),
            "serviceModes" to serviceModes,
            "serviceIds" to serviceIds,
            "updatedAt" to nowMs
        )
        if (!activeBookingId.isNullOrBlank()) {
            payload["activeBookingId"] = activeBookingId
        }
        db.getReference("barberLocations").child(uid).setValue(payload).await()
        db.getReference("presence").child(uid).setValue(
            mapOf(
                "state" to "online",
                "role" to "BARBER",
                "lastSeen" to ServerValue.TIMESTAMP
            )
        ).await()
        nowMs
    }

    suspend fun removeBarberLocationAndSetOffline(uid: String) {
        val db = rtdb ?: return
        try {
            db.getReference("barberLocations").child(uid).removeValue().await()
            db.getReference("presence").child(uid).setValue(
                mapOf(
                    "state" to "offline",
                    "role" to "BARBER",
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            ).await()
        } catch (e: Exception) {
            Log.w(TAG, "removeBarberLocationAndSetOffline warning: ${e.message}")
        }
    }

    fun observeCustomerLiveLocation(bookingId: String): Flow<CustomerLiveCoord?> = callbackFlow {
        val db = rtdb
        if (db == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val ref = db.getReference("customerLocations").child(bookingId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val lat = snapshot.child("lat").getValue(Double::class.java)
                val lng = snapshot.child("lng").getValue(Double::class.java)
                if (lat != null && lng != null) {
                    trySend(
                        CustomerLiveCoord(
                            lat = lat,
                            lng = lng,
                            accuracyMeters = snapshot.child("accuracyMeters").getValue(Double::class.java) ?: 0.0,
                            updatedAtMs = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L
                        )
                    )
                } else {
                    trySend(null)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(null)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    companion object {
        private const val TAG = "ProRealtimeLocationRepo"
    }
}
