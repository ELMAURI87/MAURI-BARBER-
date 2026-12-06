package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    CUSTOMER,
    BARBER,
    ADMIN;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class BarberApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED;

    companion object {
        fun fromRaw(raw: String?): BarberApprovalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ServiceCategory(val labelEs: String) {
    HAIRCUT("Corte"),
    BEARD("Barba"),
    SHAVE("Afeitado"),
    TREATMENT("Tratamientos"),
    COMBO("Corte y barba");

    companion object {
        fun fromRaw(raw: String?): ServiceCategory =
            entries.firstOrNull { it.name == raw } ?: HAIRCUT
    }
}

enum class ServiceMode(val labelEs: String) {
    HOME("A domicilio"),
    SHOP("En barbería");

    companion object {
        fun fromRaw(raw: String?): ServiceMode =
            entries.firstOrNull { it.name == raw } ?: HOME
    }
}

enum class BookingStatus(val wireValue: String, val labelEs: String) {
    REQUESTED("requested", "Solicitada"),
    SEARCHING("searching", "Buscando barbero"),
    OFFERED("offered", "Oferta enviada"),
    ACCEPTED("accepted", "Aceptada"),
    BARBER_EN_ROUTE("barber_en_route", "En camino"),
    ARRIVED("arrived", "Barbero llegado"),
    IN_SERVICE("in_service", "En servicio"),
    COMPLETED("completed", "Completada"),
    CANCELLED("cancelled", "Cancelada"),
    EXPIRED("expired", "Expirada");

    fun isActive(): Boolean = this in setOf(
        REQUESTED, SEARCHING, OFFERED, ACCEPTED, BARBER_EN_ROUTE, ARRIVED, IN_SERVICE
    )

    fun isTrackable(): Boolean = this in setOf(
        ACCEPTED, BARBER_EN_ROUTE, ARRIVED, IN_SERVICE
    )

    fun isTerminal(): Boolean = this in setOf(COMPLETED, CANCELLED, EXPIRED)

    companion object {
        fun fromRaw(raw: String?): BookingStatus =
            entries.firstOrNull { it.wireValue == raw } ?: REQUESTED
    }
}

enum class PaymentMethod(val labelEs: String) {
    CARD("Tarjeta bancaria"),
    CASH("Efectivo");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class PaymentStatus(val labelEs: String) {
    UNPAID("Pendiente"),
    AUTHORIZED("Autorizado"),
    PAID("Confirmado"),
    REFUNDED("Reembolsado"),
    FAILED("Fallido");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val phoneNumber: String? = null,
    val phoneVerified: Boolean = false,
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val role: String = UserRole.CUSTOMER.name,
    val active: Boolean = true,
    val locale: String = "es-ES",
    val fcmTokens: List<String> = emptyList(),
    @ServerTimestamp val gdprConsentAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarberProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val approvalStatus: String = BarberApprovalStatus.PENDING.name,
    val bio: String? = null,
    val yearsExperience: Long? = null,
    val serviceIds: List<String> = emptyList(),
    val serviceModes: List<String> = listOf(ServiceMode.HOME.name),
    val shopId: String? = null,
    val available: Boolean = false,
    val online: Boolean = false,
    val maxRadiusKm: Double = 10.0,
    val baseLat: Double? = null,
    val baseLng: Double? = null,
    val geohash: String? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Long = 0L,
    val stripeOnboardingComplete: Boolean = false,
    val stripePayoutsEnabled: Boolean = false,
    val activeBookingId: String? = null,
    val portfolioUrls: List<String> = emptyList(),
    val startingPriceCents: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteBarber(
    @DocumentId val id: String = "",
    val barberId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedAddress(
    @DocumentId val id: String = "",
    val label: String = "",
    val exactAddress: String = "",
    val floorDoor: String? = null,
    val postalCode: String = "",
    val city: String = "",
    val latitude: Double = 40.4168,
    val longitude: Double = -3.7038,
    val accessNotes: String? = null,
    val primary: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerBarberId: String = "",
    val name: String = "",
    val address: String = "",
    val city: String = "",
    val postalCode: String = "",
    val countryCode: String = "ES",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val geohash: String = "",
    val phoneNumber: String? = null,
    val openingHours: Map<String, String> = emptyMap(),
    val active: Boolean = true,
    val verified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarberService(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = ServiceCategory.HAIRCUT.name,
    val description: String? = null,
    val durationMinutes: Long = 30L,
    val basePriceCents: Long = 0L,
    val currency: String = "EUR",
    val allowedModes: List<String> = listOf(ServiceMode.HOME.name, ServiceMode.SHOP.name),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookingStatusHistoryItem(
    val status: String = BookingStatus.REQUESTED.wireValue,
    val changedBy: String = "",
    val actorRole: String = "SYSTEM",
    val note: String? = null,
    val timestampIso: String = ""
)

@Keep
@IgnoreExtraProperties
data class Booking(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val barberId: String? = null,
    val shopId: String? = null,
    val serviceIds: List<String> = emptyList(),
    val serviceMode: String = ServiceMode.HOME.name,
    val status: String = BookingStatus.REQUESTED.wireValue,
    val scheduledAt: Timestamp? = null,
    val estimatedDurationMinutes: Long = 30L,
    val subtotalCents: Long = 0L,
    val homeFeeCents: Long = 0L,
    val commissionCents: Long = 0L,
    val totalCents: Long = 0L,
    val currency: String = "EUR",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val publicAreaLabel: String = "",
    val approximateLat: Double = 0.0,
    val approximateLng: Double = 0.0,
    val geohash: String = "",
    val currentOfferBarberId: String? = null,
    val offerExpiresAt: Timestamp? = null,
    val offeredBarberIds: List<String> = emptyList(),
    val rejectedBarberIds: List<String> = emptyList(),
    val statusHistory: List<BookingStatusHistoryItem> = emptyList(),
    val cancellationReason: String? = null,
    val cancelledBy: String? = null,
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookingPrivateAddress(
    @DocumentId val id: String = "",
    val exactAddress: String = "",
    val streetNumber: String? = null,
    val floorDoor: String? = null,
    val postalCode: String = "",
    val city: String = "",
    val exactLat: Double = 0.0,
    val exactLng: Double = 0.0,
    val accessNotes: String? = null,
    val customerPhone: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val customerId: String = "",
    val barberId: String = "",
    val rating: Long = 5L,
    val comment: String? = null,
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val customerId: String = "",
    val barberId: String = "",
    val method: String = PaymentMethod.CASH.name,
    val status: String = "PENDING",
    val amountCents: Long = 0L,
    val commissionCents: Long = 0L,
    val barberNetCents: Long = 0L,
    val currency: String = "EUR",
    val stripePaymentIntentId: String? = null,
    val stripeChargeId: String? = null,
    val stripeTransferId: String? = null,
    val stripeRefundId: String? = null,
    val cashConfirmedBy: String? = null,
    val cashConfirmedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "SYSTEM",
    val bookingId: String? = null,
    val read: Boolean = false,
    val readAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val platformCommissionBps: Long = 1500L,
    val homeServiceFeeCents: Long = 500L,
    val offerTimeoutSeconds: Long = 45L,
    val maxDispatchAttempts: Long = 5L,
    val staleLocationMaxAgeSeconds: Long = 120L,
    val defaultCurrency: String = "EUR",
    val supportEmail: String? = "soporte@mauribarber.es",
    val updatedBy: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookingId: String? = null,
    val category: String = "OTHER",
    val subject: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val priority: String = "MEDIUM",
    val adminNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Transient / Realtime models (never written raw as Firestore documents)

data class LiveBarberLocation(
    val barberId: String,
    val lat: Double,
    val lng: Double,
    val geohash: String = "",
    val heading: Float = 0f,
    val accuracyMeters: Double? = null,
    val online: Boolean = false,
    val available: Boolean = false,
    val approvalStatus: String = BarberApprovalStatus.PENDING.name,
    val maxRadiusKm: Double = 10.0,
    val updatedAtMs: Long = 0L
)

data class NearbyBarberMatch(
    val barberId: String,
    val distanceKm: Double,
    val etaMinutes: Int,
    val distanceSource: String,
    val ratingAvg: Double,
    val maxRadiusKm: Double,
    val lat: Double,
    val lng: Double
)

data class EnrichedBarberCard(
    val profile: BarberProfile,
    val liveLocation: LiveBarberLocation?,
    val distanceKm: Double?,
    val etaMinutes: Int?,
    val startingPriceCents: Long?,
    val offeredServices: List<BarberService>,
    val favorite: Boolean
)

data class BarberFilterState(
    val searchQuery: String = "",
    val serviceMode: ServiceMode = ServiceMode.HOME,
    val selectedServiceId: String? = null,
    val maxPriceEuros: Int? = null,
    val minRating: Double = 0.0,
    val maxDistanceKm: Double = 25.0,
    val availableOnly: Boolean = true
)

data class CountryDialCode(
    val isoCode: String,
    val nameEs: String,
    val dialCode: String,
    val flag: String
)

data class ClientPricingBreakdown(
    val subtotalCents: Long,
    val homeFeeCents: Long,
    val totalCents: Long,
    val estimatedDurationMinutes: Long,
    val currency: String = "EUR"
)

data class PaymentIntentResult(
    val paymentId: String,
    val clientSecret: String,
    val amountCents: Long,
    val currency: String
)

data class CreateBookingResult(
    val bookingId: String,
    val deduplicated: Boolean,
    val dispatchStatus: String?,
    val offeredBarberId: String?
)
