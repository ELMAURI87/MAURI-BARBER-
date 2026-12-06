package com.example.core.firebase

import android.util.Log
import com.example.BuildConfig
import com.example.core.model.BarberApprovalStatus
import com.example.core.model.LiveBarberLocation
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

/**
 * Observes temporary real-time GPS positions from Firebase Realtime Database.
 * Never fabricates positions or ETAs: emits empty maps or `null` when RTDB has no
 * fresh live coordinate or has not yet been activated in Firebase Console.
 */
class RealtimeLocationRepository {

    private val database: FirebaseDatabase? by lazy {
        try {
            val url = BuildConfig.FIREBASE_RTDB_URL.trim()
            if (url.startsWith("https://")) {
                FirebaseDatabase.getInstance(url)
            } else {
                FirebaseDatabase.getInstance()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Realtime Database not initialized yet: ${e.message}")
            null
        }
    }

    fun observeAvailableBarberLocations(): Flow<Map<String, LiveBarberLocation>> {
        val db = database ?: return flowOf(emptyMap())
        return callbackFlow {
            val ref = db.reference.child("barberLocations")
                .orderByChild("available")
                .equalTo(true)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val result = mutableMapOf<String, LiveBarberLocation>()
                    for (child in snapshot.children) {
                        val parsed = parseBarberLocation(child)
                        if (parsed != null &&
                            parsed.online &&
                            parsed.available &&
                            parsed.approvalStatus == BarberApprovalStatus.APPROVED.name
                        ) {
                            result[parsed.barberId] = parsed
                        }
                    }
                    trySend(result)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB barberLocations cancelled: ${error.message}")
                    trySend(emptyMap())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    fun observeSingleBarberLocation(barberId: String): Flow<LiveBarberLocation?> {
        if (barberId.isBlank()) return flowOf(null)
        val db = database ?: return flowOf(null)
        return callbackFlow {
            val ref = db.reference.child("barberLocations").child(barberId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(null)
                        return
                    }
                    trySend(parseBarberLocation(snapshot))
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB barberLocations/$barberId cancelled: ${error.message}")
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    suspend fun publishCustomerBookingLocation(
        bookingId: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Double? = null
    ) {
        val db = database ?: return
        try {
            val payload = mutableMapOf<String, Any>(
                "lat" to lat,
                "lng" to lng,
                "updatedAt" to ServerValue.TIMESTAMP
            )
            if (accuracyMeters != null) {
                payload["accuracyMeters"] = accuracyMeters
            }
            db.reference.child("customerLocations").child(bookingId).setValue(payload).await()
        } catch (e: Exception) {
            Log.w(TAG, "Could not publish customer location: ${e.message}")
        }
    }

    suspend fun clearCustomerBookingLocation(bookingId: String) {
        val db = database ?: return
        try {
            db.reference.child("customerLocations").child(bookingId).removeValue().await()
        } catch (e: Exception) {
            Log.w(TAG, "Could not clear customer location: ${e.message}")
        }
    }

    fun bindCustomerPresence(userId: String): () -> Unit {
        val db = database ?: return {}
        if (userId.isBlank()) return {}
        return try {
            val presenceRef = db.reference.child("presence").child(userId)
            val offlinePayload = mapOf(
                "state" to "offline",
                "role" to "CUSTOMER",
                "lastSeen" to ServerValue.TIMESTAMP
            )
            val onlinePayload = mapOf(
                "state" to "online",
                "role" to "CUSTOMER",
                "lastSeen" to ServerValue.TIMESTAMP
            )
            presenceRef.onDisconnect().setValue(offlinePayload)
            presenceRef.setValue(onlinePayload)
            val detach: () -> Unit = {
                presenceRef.setValue(offlinePayload)
            }
            detach
        } catch (e: Exception) {
            Log.w(TAG, "Presence binding skipped: ${e.message}")
            val noop: () -> Unit = {}
            noop
        }
    }

    private fun parseBarberLocation(snapshot: DataSnapshot): LiveBarberLocation? {
        val barberId = snapshot.key ?: return null
        val lat = (snapshot.child("lat").value as? Number)?.toDouble() ?: return null
        val lng = (snapshot.child("lng").value as? Number)?.toDouble() ?: return null
        return LiveBarberLocation(
            barberId = barberId,
            lat = lat,
            lng = lng,
            geohash = snapshot.child("geohash").value as? String ?: "",
            heading = (snapshot.child("heading").value as? Number)?.toFloat() ?: 0f,
            accuracyMeters = (snapshot.child("accuracyMeters").value as? Number)?.toDouble(),
            online = snapshot.child("online").value as? Boolean ?: false,
            available = snapshot.child("available").value as? Boolean ?: false,
            approvalStatus = snapshot.child("approvalStatus").value as? String
                ?: BarberApprovalStatus.PENDING.name,
            maxRadiusKm = (snapshot.child("maxRadiusKm").value as? Number)?.toDouble() ?: 10.0,
            updatedAtMs = (snapshot.child("updatedAt").value as? Number)?.toLong() ?: 0L
        )
    }

    private companion object {
        const val TAG = "RealtimeLocationRepo"
    }
}
