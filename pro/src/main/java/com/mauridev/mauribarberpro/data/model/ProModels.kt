package com.mauridev.mauribarberpro.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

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
    val role: String = "BARBER",
    val active: Boolean = true,
    val locale: String = "es-ES",
    val fcmTokens: List<String> = emptyList(),
    val gdprConsentAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarberProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val businessName: String? = null,
    val photoUrl: String? = null,
    val approvalStatus: String = "PENDING", // PENDING, APPROVED, REJECTED, SUSPENDED
    val bio: String? = null,
    val city: String? = null,
    val workZone: String? = null,
    val verificationNote: String? = null,
    val yearsExperience: Int? = null,
    val serviceIds: List<String> = emptyList(),
    val serviceModes: List<String> = listOf("HOME"), // HOME, SHOP
    val shopId: String? = null,
    val available: Boolean = false,
    val online: Boolean = false,
    val availabilityPaused: Boolean = false,
    val maxRadiusKm: Double = 12.0,
    val baseLat: Double? = null,
    val baseLng: Double? = null,
    val geohash: String? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val stripeOnboardingComplete: Boolean = false,
    val stripePayoutsEnabled: Boolean = false,
    val activeBookingId: String? = null,
    val portfolioUrls: List<String> = emptyList(),
    val startingPriceCents: Int? = null,
    val customServicePrices: Map<String, Long> = emptyMap(),
    val customServiceDurations: Map<String, Long> = emptyMap(),
    val weeklySchedule: Map<String, String> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarberPayoutStatus(
    @DocumentId val id: String = "",
    val barberId: String = "",
    val stripeAccountId: String? = null,
    val chargesEnabled: Boolean = false,
    val payoutsEnabled: Boolean = false,
    val detailsSubmitted: Boolean = false,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "HAIRCUT",
    val description: String? = null,
    val durationMinutes: Int = 30,
    val basePriceCents: Int = 2000,
    val currency: String = "EUR",
    val allowedModes: List<String> = listOf("HOME", "SHOP"),
    val active: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class BookingRecord(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val barberId: String? = null,
    val shopId: String? = null,
    val serviceIds: List<String> = emptyList(),
    val serviceNamesSnapshot: List<String> = emptyList(),
    val serviceMode: String = "HOME",
    val status: String = "requested",
    val scheduledAt: Timestamp? = null,
    val estimatedDurationMinutes: Int = 30,
    val publicAreaLabel: String = "",
    val approximateLat: Double = 40.4168,
    val approximateLng: Double = -3.7038,
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PENDING",
    val subtotalCents: Int = 0,
    val homeFeeCents: Int = 0,
    val commissionCents: Int = 0,
    val barberNetCents: Int = 0,
    val totalCents: Int = 0,
    val currency: String = "EUR",
    val currentOfferBarberId: String? = null,
    val offerExpiresAt: Timestamp? = null,
    val customerNotes: String? = null,
    val cancellationReason: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookingPrivateAddress(
    @DocumentId val id: String = "",
    val exactAddress: String = "",
    val floorDoor: String? = null,
    val postalCode: String = "",
    val city: String = "",
    val exactLat: Double = 0.0,
    val exactLng: Double = 0.0,
    val accessNotes: String? = null,
    val customerPhone: String? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val customerId: String = "",
    val barberId: String? = null,
    val method: String = "CASH",
    val status: String = "PENDING", // PENDING, REQUIRES_ACTION, SUCCEEDED, CASH_CONFIRMED, FAILED, REFUNDED
    val amountCents: Int = 0,
    val commissionCents: Int = 0,
    val barberNetCents: Int = 0,
    val currency: String = "EUR",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReviewRecord(
    @DocumentId val id: String = "",
    val bookingId: String = "",
    val customerId: String = "",
    val barberId: String = "",
    val rating: Int = 5,
    val comment: String? = null,
    val publicVisible: Boolean = true,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "SYSTEM",
    val bookingId: String? = null,
    val read: Boolean = false,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicketRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookingId: String? = null,
    val category: String = "ACCOUNT",
    val subject: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val priority: String = "MEDIUM",
    val adminNotes: String? = null,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedTimeSlot(
    @DocumentId val id: String = "",
    val startAt: Timestamp? = null,
    val endAt: Timestamp? = null,
    val reason: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    val platformCommissionBps: Int = 1500,
    val homeServiceFeeCents: Int = 500,
    val offerTimeoutSeconds: Int = 45,
    val maxDispatchAttempts: Int = 5,
    val staleLocationMaxAgeSeconds: Int = 120,
    val defaultCurrency: String = "EUR",
    val supportEmail: String = "soporte@mauribarber.es"
)

data class CustomerLiveCoord(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Double = 0.0,
    val updatedAtMs: Long = 0L
)

enum class HeartbeatHealth {
    IDLE,
    HEALTHY,
    RECONNECTING,
    EXPIRED
}

data class LocationTelemetryState(
    val isTracking: Boolean = false,
    val isEnRouteMode: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyMeters: Float = 0f,
    val speedMps: Float = 0f,
    val heading: Float = 0f,
    val lastPublishedAtMs: Long = 0L,
    val isNetworkConnected: Boolean = true,
    val heartbeat: HeartbeatHealth = HeartbeatHealth.IDLE,
    val lastError: String? = null
)

data class ProEarningsSummary(
    val dailyNetCents: Long = 0L,
    val weeklyNetCents: Long = 0L,
    val monthlyNetCents: Long = 0L,
    val totalNetCents: Long = 0L,
    val cashNetCents: Long = 0L,
    val onlineNetCents: Long = 0L,
    val totalCommissionCents: Long = 0L,
    val completedServicesCount: Int = 0
)

data class BarberRegistrationDraft(
    val fullName: String = "",
    val businessName: String = "",
    val bio: String = "",
    val city: String = "Madrid",
    val workZone: String = "",
    val yearsExperience: String = "3",
    val maxRadiusKm: Int = 12,
    val offersHome: Boolean = true,
    val offersShop: Boolean = false,
    val selectedServiceIds: Set<String> = emptySet(),
    val customPricesEuros: Map<String, String> = emptyMap(),
    val customDurationsMin: Map<String, String> = emptyMap(),
    val verificationNote: String = "",
    val photoUrl: String? = null,
    val portfolioUrls: List<String> = emptyList()
)

enum class ProTab(val label: String) {
    RADAR("Radar"),
    AGENDA("Agenda"),
    EARNINGS("Ingresos"),
    PROFILE("Perfil")
}

sealed interface ProSubScreen {
    data object None : ProSubScreen
    data object ProfileEdit : ProSubScreen
    data object PortfolioGallery : ProSubScreen
    data object ServicesPricing : ProSubScreen
    data object Notifications : ProSubScreen
    data object Reviews : ProSubScreen
    data object Support : ProSubScreen
    data object Legal : ProSubScreen
}
