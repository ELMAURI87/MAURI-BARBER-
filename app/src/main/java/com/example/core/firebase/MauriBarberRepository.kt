package com.example.core.firebase

import android.content.Context
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberApprovalStatus
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingPrivateAddress
import com.example.core.model.FavoriteBarber
import com.example.core.model.PaymentRecord
import com.example.core.model.PlatformSettings
import com.example.core.model.Review
import com.example.core.model.SavedAddress
import com.example.core.model.Shop
import com.example.core.model.SupportTicket
import com.example.core.model.UserNotification
import com.example.core.model.UserProfile
import com.example.core.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MauriBarberRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión antes de acceder a Firestore.")

    // --- USERS ---

    fun observeCurrentUser(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId no puede estar vacío" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCustomerProfile(
        displayName: String,
        phoneNumberE164: String?
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val currentUser = auth.currentUser
                ?: throw IllegalStateException("Debes iniciar sesión antes de crear tu perfil.")
            val uid = currentUser.uid
            val trimmedName = displayName.trim()
            require(trimmedName.length in 2..80) {
                "El nombre debe tener entre 2 y 80 caracteres."
            }
            val tokenPhone = currentUser.phoneNumber
            val effectivePhone = tokenPhone ?: phoneNumberE164?.trim()?.takeIf { it.isNotBlank() }
            val isVerifiedByToken = tokenPhone != null && effectivePhone == tokenPhone

            docPath = "users/$uid"
            val payload = mapOf<String, Any?>(
                "uid" to uid,
                "displayName" to trimmedName,
                "phoneNumber" to effectivePhone,
                "phoneVerified" to isVerifiedByToken,
                "photoUrl" to currentUser.photoUrl?.toString()?.take(512),
                "role" to UserRole.CUSTOMER.name,
                "active" to true,
                "locale" to "es-ES",
                "gdprConsentAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerProfile(
        displayName: String,
        phoneNumberE164: String?
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val currentUser = auth.currentUser
                ?: throw IllegalStateException("Debes iniciar sesión para actualizar tu perfil.")
            val uid = currentUser.uid
            val trimmedName = displayName.trim()
            require(trimmedName.length in 2..80) {
                "El nombre debe tener entre 2 y 80 caracteres."
            }
            val tokenPhone = currentUser.phoneNumber
            val cleanPhone = phoneNumberE164?.trim()?.takeIf { it.isNotBlank() }
            val phoneVerified = tokenPhone != null && cleanPhone == tokenPhone

            docPath = "users/$uid"
            val updates = mutableMapOf<String, Any>(
                "displayName" to trimmedName,
                "phoneVerified" to phoneVerified,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanPhone != null) {
                updates["phoneNumber"] = cleanPhone
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun registerFcmToken(token: String): Result<Unit> {
        if (token.isBlank()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            @Suppress("UNCHECKED_CAST")
            val existing = (snap.get("fcmTokens") as? List<String>) ?: emptyList()
            if (existing.contains(token)) return Result.success(Unit)
            val bounded = (listOf(token) + existing).distinct().take(5)
            docRef.update(
                mapOf(
                    "fcmTokens" to bounded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unregisterFcmToken(token: String): Result<Unit> {
        if (token.isBlank()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("users").document(uid).update(
                "fcmTokens", FieldValue.arrayRemove(token),
                "updatedAt", FieldValue.serverTimestamp()
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- SERVICES, BARBERS & SHOPS ---

    fun observeActiveServices(): Flow<List<BarberService>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("services")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BarberService::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.basePriceCents }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "services", uid)
                    throw error
                }
        )
    }

    fun observeApprovedBarbers(): Flow<List<BarberProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("barbers")
                .whereEqualTo("approvalStatus", BarberApprovalStatus.APPROVED.name)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BarberProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "barbers", uid)
                    throw error
                }
        )
    }

    fun observeBarberById(barberId: String): Flow<BarberProfile?> = flow {
        val uid = requireUserId()
        require(barberId.isNotBlank())
        val path = "barbers/$barberId"
        emitAll(
            db.collection("barbers").document(barberId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        BarberProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeActiveShops(): Flow<List<Shop>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("shops")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Shop::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "shops", uid)
                    throw error
                }
        )
    }

    fun observeGlobalSettings(): Flow<PlatformSettings> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("settings").document("global")
                .snapshots()
                .map { snap ->
                    snap.toObject(
                        PlatformSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: PlatformSettings()
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, "settings/global", uid)
                    emit(PlatformSettings())
                }
        )
    }

    // --- BOOKINGS & PRIVATE ADDRESS ---

    fun observeCustomerBookings(customerId: String): Flow<List<Booking>> = flow {
        require(customerId.isNotBlank())
        emitAll(
            db.collection("bookings")
                .whereEqualTo("customerId", customerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Booking::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "bookings", customerId)
                    throw error
                }
        )
    }

    fun observeBookingById(bookingId: String): Flow<Booking?> = flow {
        val uid = requireUserId()
        require(bookingId.isNotBlank())
        val path = "bookings/$bookingId"
        emitAll(
            db.collection("bookings").document(bookingId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        Booking::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeBookingPrivateAddress(bookingId: String): Flow<BookingPrivateAddress?> = flow {
        val uid = requireUserId()
        val path = "bookings/$bookingId/private/address"
        emitAll(
            db.collection("bookings").document(bookingId)
                .collection("private").document("address")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        BookingPrivateAddress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    emit(null)
                }
        )
    }

    // --- REVIEWS (1:1 WITH COMPLETED BOOKING) ---

    fun observeBarberReviews(barberId: String): Flow<List<Review>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("reviews")
                .whereEqualTo("barberId", barberId)
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Review::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "reviews", uid)
                    throw error
                }
        )
    }

    fun observeCustomerReviews(customerId: String): Flow<List<Review>> = flow {
        require(customerId.isNotBlank())
        emitAll(
            db.collection("reviews")
                .whereEqualTo("customerId", customerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Review::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "reviews", customerId)
                    throw error
                }
        )
    }

    suspend fun submitVerifiedReview(
        bookingId: String,
        barberId: String,
        rating: Int,
        comment: String?
    ): Result<Unit> {
        val path = "reviews/$bookingId"
        return try {
            val uid = requireUserId()
            require(bookingId.isNotBlank() && barberId.isNotBlank())
            require(rating in 1..5) { "La valoración debe estar entre 1 y 5 estrellas." }
            val trimmedComment = comment?.trim()?.takeIf { it.isNotEmpty() }
            if (trimmedComment != null) {
                require(trimmedComment.length <= 600) {
                    "El comentario no puede superar 600 caracteres."
                }
            }
            val payload = mapOf<String, Any?>(
                "bookingId" to bookingId,
                "customerId" to uid,
                "barberId" to barberId,
                "rating" to rating,
                "comment" to trimmedComment,
                "publicVisible" to true,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("reviews").document(bookingId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- PAYMENTS (READ-ONLY ON CLIENT; CONFIRMED BY SERVER WEBHOOK) ---

    fun observeBookingPayments(customerId: String): Flow<List<PaymentRecord>> = flow {
        require(customerId.isNotBlank())
        emitAll(
            db.collection("payments")
                .whereEqualTo("customerId", customerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PaymentRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "payments", customerId)
                    throw error
                }
        )
    }

    // --- FAVORITES (USER SUBCOLLECTION) ---

    fun observeFavorites(userId: String): Flow<List<FavoriteBarber>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/favorites"
        emitAll(
            db.collection("users").document(userId).collection("favorites")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FavoriteBarber::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun toggleFavorite(barber: BarberProfile, currentlyFavorite: Boolean): Result<Boolean> {
        var path = "users/unauthenticated/favorites/${barber.id}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("favorites").document(barber.id)
            path = ref.path
            if (currentlyFavorite) {
                ref.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf<String, Any?>(
                    "barberId" to barber.id,
                    "displayName" to barber.displayName.trim().take(80),
                    "photoUrl" to barber.photoUrl?.take(512),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SAVED ADDRESSES (USER SUBCOLLECTION) ---

    fun observeSavedAddresses(userId: String): Flow<List<SavedAddress>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/saved_addresses"
        emitAll(
            db.collection("users").document(userId).collection("saved_addresses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedAddress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<SavedAddress> { it.primary }
                            .thenByDescending { it.updatedAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveAddress(
        addressId: String?,
        label: String,
        exactAddress: String,
        floorDoor: String?,
        postalCode: String,
        city: String,
        latitude: Double,
        longitude: Double,
        accessNotes: String?,
        primary: Boolean
    ): Result<String> {
        var path = "users/unauthenticated/saved_addresses"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim()
            val cleanAddr = exactAddress.trim()
            val cleanCp = postalCode.trim()
            val cleanCity = city.trim()
            require(cleanLabel.length in 2..40) { "La etiqueta debe tener entre 2 y 40 caracteres." }
            require(cleanAddr.length in 5..200) { "Introduce una dirección completa." }
            require(MauriBarberDomainLogic.isValidSpanishPostalCode(cleanCp)) {
                "Introduce un código postal español válido (5 dígitos)."
            }
            require(cleanCity.length in 2..80) { "Introduce la ciudad." }
            require(MauriBarberDomainLogic.isWithinSpainBounds(latitude, longitude)) {
                "La dirección debe situarse dentro de España."
            }

            val col = db.collection("users").document(uid).collection("saved_addresses")
            val docRef = if (addressId.isNullOrBlank()) col.document() else col.document(addressId)
            path = docRef.path

            val cleanFloor = floorDoor?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val cleanNotes = accessNotes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            if (addressId.isNullOrBlank()) {
                val payload = mapOf<String, Any?>(
                    "label" to cleanLabel,
                    "exactAddress" to cleanAddr,
                    "floorDoor" to cleanFloor,
                    "postalCode" to cleanCp,
                    "city" to cleanCity,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "accessNotes" to cleanNotes,
                    "primary" to primary,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "label" to cleanLabel,
                    "exactAddress" to cleanAddr,
                    "floorDoor" to cleanFloor,
                    "postalCode" to cleanCp,
                    "city" to cleanCity,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "accessNotes" to cleanNotes,
                    "primary" to primary,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(payload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedAddress(addressId: String): Result<Unit> {
        var path = "users/unauthenticated/saved_addresses/$addressId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("saved_addresses").document(addressId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---

    fun observeUserNotifications(userId: String): Flow<List<UserNotification>> = flow {
        require(userId.isNotBlank())
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "notifications", userId)
                    throw error
                }
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "readAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- SUPPORT TICKETS ---

    fun observeSupportTickets(userId: String): Flow<List<SupportTicket>> = flow {
        require(userId.isNotBlank())
        emitAll(
            db.collection("support_tickets")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SupportTicket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, "support_tickets", userId)
                    throw error
                }
        )
    }

    suspend fun createSupportTicket(
        category: String,
        subject: String,
        description: String,
        priority: String = "MEDIUM",
        bookingId: String? = null
    ): Result<String> {
        var path = "support_tickets"
        return try {
            val uid = requireUserId()
            require(subject.trim().length in 3..140) { "El asunto debe tener entre 3 y 140 caracteres." }
            require(description.trim().length in 10..2000) { "Describe la incidencia con al menos 10 caracteres." }
            val docRef = db.collection("support_tickets").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "bookingId" to bookingId?.takeIf { it.isNotBlank() },
                "category" to category,
                "subject" to subject.trim(),
                "description" to description.trim(),
                "status" to "OPEN",
                "priority" to priority,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
