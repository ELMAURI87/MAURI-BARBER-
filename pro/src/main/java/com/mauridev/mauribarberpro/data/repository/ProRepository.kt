package com.mauridev.mauribarberpro.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.mauridev.mauribarberpro.R
import com.mauridev.mauribarberpro.data.model.BarberPayoutStatus
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.BarberRegistrationDraft
import com.mauridev.mauribarberpro.data.model.BlockedTimeSlot
import com.mauridev.mauribarberpro.data.model.BookingPrivateAddress
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.NotificationRecord
import com.mauridev.mauribarberpro.data.model.PaymentRecord
import com.mauridev.mauribarberpro.data.model.PlatformSettings
import com.mauridev.mauribarberpro.data.model.ReviewRecord
import com.mauridev.mauribarberpro.data.model.ServiceItem
import com.mauridev.mauribarberpro.data.model.SupportTicketRecord
import com.mauridev.mauribarberpro.data.model.UserProfile
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class ProRepository(private val context: Context) {

    private val db: FirebaseFirestore by lazy {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
    }

    private val storage: FirebaseStorage by lazy {
        FirebaseStorage.getInstance()
    }

    // =========================================================================
    // USER & BARBER REGISTRATION / PROFILE
    // =========================================================================

    fun observeUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeUserProfile error: ${err.message}")
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(UserProfile::class.java))
            }
        awaitClose { reg.remove() }
    }

    fun observeBarberProfile(uid: String): Flow<BarberProfile?> = callbackFlow {
        val reg = db.collection("barbers").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBarberProfile error: ${err.message}")
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(BarberProfile::class.java))
            }
        awaitClose { reg.remove() }
    }

    fun observeBarberPayoutStatus(uid: String): Flow<BarberPayoutStatus?> = callbackFlow {
        val reg = db.collection("barbers").document(uid)
            .collection("private").document("payout")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBarberPayoutStatus error: ${err.message}")
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(BarberPayoutStatus::class.java))
            }
        awaitClose { reg.remove() }
    }

    suspend fun ensureBarberUserDocument(
        user: FirebaseUser,
        displayNameOverride: String? = null
    ): Result<Unit> = runCatching {
        val ref = db.collection("users").document(user.uid)
        val snap = ref.get().await()
        val now = Timestamp.now()
        val phone = user.phoneNumber?.takeIf { ProDomainLogic.isValidE164Phone(it) }
        val resolvedName = (displayNameOverride?.trim()?.takeIf { it.length >= 2 }
            ?: user.displayName?.trim()?.takeIf { it.length >= 2 }
            ?: "Profesional Mauri")
            .take(80)

        if (!snap.exists()) {
            val payload = hashMapOf<String, Any?>(
                "uid" to user.uid,
                "displayName" to resolvedName,
                "phoneNumber" to phone,
                "phoneVerified" to (phone != null),
                "email" to user.email,
                "photoUrl" to user.photoUrl?.toString(),
                "role" to "BARBER",
                "active" to true,
                "locale" to "es-ES",
                "gdprConsentAt" to now,
                "createdAt" to now,
                "updatedAt" to now
            )
            ref.set(payload).await()
        } else if (displayNameOverride != null && displayNameOverride.trim().length >= 2) {
            ref.update(
                mapOf(
                    "displayName" to resolvedName,
                    "updatedAt" to now
                )
            ).await()
        }
    }

    suspend fun registerOrSubmitBarberProfile(
        user: FirebaseUser,
        draft: BarberRegistrationDraft,
        servicesCatalog: List<ServiceItem>
    ): Result<Unit> = runCatching {
        ensureBarberUserDocument(user, draft.fullName).getOrThrow()

        val now = Timestamp.now()
        val modes = buildList {
            if (draft.offersHome) add("HOME")
            if (draft.offersShop) add("SHOP")
        }.ifEmpty { listOf("HOME") }

        val customPricesCents = mutableMapOf<String, Long>()
        val customDurations = mutableMapOf<String, Long>()
        draft.selectedServiceIds.forEach { svcId ->
            val catalogItem = servicesCatalog.firstOrNull { it.id == svcId }
            val eurInput = draft.customPricesEuros[svcId]?.replace(",", ".")?.toDoubleOrNull()
            val priceCents = if (eurInput != null && eurInput >= 1.0 && eurInput <= 1000.0) {
                (eurInput * 100.0).toLong()
            } else {
                (catalogItem?.basePriceCents ?: 2000).toLong()
            }
            val durInput = draft.customDurationsMin[svcId]?.toLongOrNull()
            val durationMin = if (durInput != null && durInput in 5L..240L) {
                durInput
            } else {
                (catalogItem?.durationMinutes ?: 30).toLong()
            }
            customPricesCents[svcId] = priceCents
            customDurations[svcId] = durationMin
        }

        val minStartingPrice = customPricesCents.values.minOrNull()?.toInt() ?: 2000
        val defaultWeeklySchedule = mapOf(
            "mon" to "09:00-20:00",
            "tue" to "09:00-20:00",
            "wed" to "09:00-20:00",
            "thu" to "09:00-20:00",
            "fri" to "09:00-21:00",
            "sat" to "10:00-19:00",
            "sun" to "Cerrado"
        )

        val ref = db.collection("barbers").document(user.uid)
        val existing = ref.get().await()

        if (!existing.exists()) {
            val payload = hashMapOf<String, Any?>(
                "userId" to user.uid,
                "displayName" to draft.fullName.trim().take(80),
                "businessName" to draft.businessName.trim().take(100).ifBlank { null },
                "photoUrl" to draft.photoUrl,
                "approvalStatus" to "PENDING",
                "bio" to draft.bio.trim().take(500).ifBlank { null },
                "city" to draft.city.trim().take(80).ifBlank { "Madrid" },
                "workZone" to draft.workZone.trim().take(120).ifBlank { null },
                "verificationNote" to draft.verificationNote.trim().take(400).ifBlank { null },
                "yearsExperience" to (draft.yearsExperience.toIntOrNull()?.coerceIn(0, 70) ?: 1),
                "serviceIds" to draft.selectedServiceIds.toList(),
                "serviceModes" to modes,
                "available" to false,
                "online" to false,
                "availabilityPaused" to false,
                "maxRadiusKm" to draft.maxRadiusKm.coerceIn(1, 50).toDouble(),
                "ratingAvg" to 0.0,
                "ratingCount" to 0,
                "stripeOnboardingComplete" to false,
                "stripePayoutsEnabled" to false,
                "portfolioUrls" to draft.portfolioUrls.take(12),
                "startingPriceCents" to minStartingPrice,
                "customServicePrices" to customPricesCents,
                "customServiceDurations" to customDurations,
                "weeklySchedule" to defaultWeeklySchedule,
                "createdAt" to now,
                "updatedAt" to now
            )
            ref.set(payload).await()
        } else {
            val updates = hashMapOf<String, Any?>(
                "displayName" to draft.fullName.trim().take(80),
                "businessName" to draft.businessName.trim().take(100).ifBlank { null },
                "photoUrl" to draft.photoUrl,
                "bio" to draft.bio.trim().take(500).ifBlank { null },
                "city" to draft.city.trim().take(80).ifBlank { "Madrid" },
                "workZone" to draft.workZone.trim().take(120).ifBlank { null },
                "verificationNote" to draft.verificationNote.trim().take(400).ifBlank { null },
                "yearsExperience" to (draft.yearsExperience.toIntOrNull()?.coerceIn(0, 70) ?: 1),
                "serviceIds" to draft.selectedServiceIds.toList(),
                "serviceModes" to modes,
                "maxRadiusKm" to draft.maxRadiusKm.coerceIn(1, 50).toDouble(),
                "portfolioUrls" to draft.portfolioUrls.take(12),
                "startingPriceCents" to minStartingPrice,
                "customServicePrices" to customPricesCents,
                "customServiceDurations" to customDurations,
                "updatedAt" to now
            )
            ref.update(updates).await()
        }
    }

    suspend fun updateBarberProfileFields(
        uid: String,
        updates: Map<String, Any?>
    ): Result<Unit> = runCatching {
        require(uid.isNotBlank()) { "Identificador profesional no válido." }
        val allowed = setOf(
            "displayName", "businessName", "photoUrl", "bio", "city", "workZone",
            "verificationNote", "yearsExperience", "serviceIds", "serviceModes", "shopId",
            "maxRadiusKm", "portfolioUrls", "startingPriceCents", "customServicePrices",
            "customServiceDurations", "weeklySchedule", "availabilityPaused"
        )
        require(updates.keys.all { it in allowed }) { "El perfil contiene campos protegidos." }
        val withTs = updates.toMutableMap()
        withTs["updatedAt"] = Timestamp.now()
        db.collection("barbers").document(uid).update(withTs).await()
    }

    suspend fun registerFcmToken(uid: String, token: String) {
        if (token.isBlank()) return
        try {
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) return
            @Suppress("UNCHECKED_CAST")
            val current = (snap.get("fcmTokens") as? List<String>).orEmpty()
            val merged = (listOf(token) + current.filter { it != token }).take(5)
            ref.update(
                mapOf(
                    "fcmTokens" to merged,
                    "updatedAt" to Timestamp.now()
                )
            ).await()
        } catch (e: Exception) {
            Log.w(TAG, "registerFcmToken failed: ${e.message}")
        }
    }

    // =========================================================================
    // ZERO-PERMISSION PHOTO PICKER -> FIREBASE STORAGE UPLOADS
    // =========================================================================

    suspend fun uploadBarberAvatar(uid: String, uri: Uri): Result<String> = runCatching {
        val ref = storage.reference.child("users/$uid/avatar/profile_${System.currentTimeMillis()}.jpg")
        ref.putFile(uri).await()
        ref.downloadUrl.await().toString()
    }

    suspend fun uploadPortfolioPhoto(uid: String, uri: Uri): Result<String> = runCatching {
        val ref = storage.reference.child("barbers/$uid/portfolio/${UUID.randomUUID()}.jpg")
        ref.putFile(uri).await()
        ref.downloadUrl.await().toString()
    }

    suspend fun uploadVerificationDocument(uid: String, uri: Uri): Result<String> = runCatching {
        val ref = storage.reference.child("barbers/$uid/verification/${UUID.randomUUID()}.jpg")
        ref.putFile(uri).await()
        ref.downloadUrl.await().toString()
    }

    // =========================================================================
    // CATALOG, SETTINGS, OFFERS, BOOKINGS & PRIVATE ADDRESS
    // =========================================================================

    fun observeServicesCatalog(): Flow<List<ServiceItem>> = callbackFlow {
        val reg = db.collection("services")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeServicesCatalog error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(ServiceItem::class.java) }
                    ?.sortedBy { it.basePriceCents }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observePlatformSettings(): Flow<PlatformSettings> = callbackFlow {
        val reg = db.collection("settings").document("global")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(PlatformSettings())
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(PlatformSettings::class.java) ?: PlatformSettings())
            }
        awaitClose { reg.remove() }
    }

    /**
     * Real-time listener for incoming offers currently dispatched to this barber.
     */
    fun observeIncomingOffers(barberUid: String): Flow<List<BookingRecord>> = callbackFlow {
        val reg = db.collection("bookings")
            .whereEqualTo("currentOfferBarberId", barberUid)
            .whereEqualTo("status", "offered")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeIncomingOffers error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(BookingRecord::class.java) }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Real-time listener for all bookings assigned to this barber (active, upcoming, history, cancelled).
     */
    fun observeBarberBookings(barberUid: String): Flow<List<BookingRecord>> = callbackFlow {
        val reg = db.collection("bookings")
            .whereEqualTo("barberId", barberUid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBarberBookings error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(BookingRecord::class.java) }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Reads exact customer address ONLY after acceptance (enforced by Firestore rules).
     */
    fun observePrivateBookingAddress(bookingId: String): Flow<BookingPrivateAddress?> = callbackFlow {
        val reg = db.collection("bookings").document(bookingId)
            .collection("private").document("address")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observePrivateBookingAddress($bookingId): ${err.message}")
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(BookingPrivateAddress::class.java))
            }
        awaitClose { reg.remove() }
    }

    // =========================================================================
    // AGENDA BLOCKED SLOTS (OVERLAP PREVENTION)
    // =========================================================================

    fun observeBlockedSlots(barberUid: String): Flow<List<BlockedTimeSlot>> = callbackFlow {
        val reg = db.collection("barbers").document(barberUid)
            .collection("blocked_slots")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBlockedSlots error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(BlockedTimeSlot::class.java) }
                    ?.sortedBy { it.startAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun addBlockedSlot(
        barberUid: String,
        startMs: Long,
        endMs: Long,
        reason: String
    ): Result<Unit> = runCatching {
        val id = "slot_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val payload = hashMapOf(
            "startAt" to Timestamp(Date(startMs)),
            "endAt" to Timestamp(Date(endMs)),
            "reason" to reason.trim().ifBlank { "Horario bloqueado" }.take(140),
            "createdAt" to Timestamp.now()
        )
        db.collection("barbers").document(barberUid)
            .collection("blocked_slots").document(id)
            .set(payload).await()
    }

    suspend fun deleteBlockedSlot(barberUid: String, slotId: String): Result<Unit> = runCatching {
        db.collection("barbers").document(barberUid)
            .collection("blocked_slots").document(slotId)
            .delete().await()
    }

    // =========================================================================
    // PAYMENTS, REVIEWS, NOTIFICATIONS & SUPPORT
    // =========================================================================

    fun observeBarberPayments(barberUid: String): Flow<List<PaymentRecord>> = callbackFlow {
        val reg = db.collection("payments")
            .whereEqualTo("barberId", barberUid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBarberPayments error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(PaymentRecord::class.java) }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeBarberReviews(barberUid: String): Flow<List<ReviewRecord>> = callbackFlow {
        val reg = db.collection("reviews")
            .whereEqualTo("barberId", barberUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeBarberReviews error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(ReviewRecord::class.java) }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeNotifications(uid: String): Flow<List<NotificationRecord>> = callbackFlow {
        val reg = db.collection("notifications")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeNotifications error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(NotificationRecord::class.java) }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationRead(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId).update(
                mapOf("read" to true, "readAt" to Timestamp.now())
            ).await()
        } catch (e: Exception) {
            Log.w(TAG, "markNotificationRead failed: ${e.message}")
        }
    }

    fun observeSupportTickets(uid: String): Flow<List<SupportTicketRecord>> = callbackFlow {
        val reg = db.collection("support_tickets")
            .whereEqualTo("userId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeSupportTickets error: ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(SupportTicketRecord::class.java) }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createSupportTicket(
        uid: String,
        category: String,
        subject: String,
        description: String,
        bookingId: String? = null
    ): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val id = "tk_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val payload = hashMapOf<String, Any?>(
            "userId" to uid,
            "bookingId" to bookingId,
            "category" to category,
            "subject" to subject.trim().take(140),
            "description" to description.trim().take(2000),
            "status" to "OPEN",
            "priority" to "MEDIUM",
            "createdAt" to now,
            "updatedAt" to now
        )
        db.collection("support_tickets").document(id).set(payload).await()
    }

    companion object {
        private const val TAG = "ProRepository"
    }
}
