package com.example.core.domain

import com.example.core.model.BarberApprovalStatus
import com.example.core.model.BarberFilterState
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.ClientPricingBreakdown
import com.example.core.model.CountryDialCode
import com.example.core.model.EnrichedBarberCard
import com.example.core.model.LiveBarberLocation
import com.example.core.model.NearbyBarberMatch
import com.example.core.model.PlatformSettings
import com.example.core.model.ServiceMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

object MauriBarberDomainLogic {

    // Spain center default (Madrid, Puerta del Sol) used only as initial camera target before GPS fix
    const val DEFAULT_SPAIN_LAT = 40.416775
    const val DEFAULT_SPAIN_LNG = -3.703790

    val SUPPORTED_DIAL_CODES: List<CountryDialCode> = listOf(
        CountryDialCode("ES", "España", "+34", "🇪🇸"),
        CountryDialCode("PT", "Portugal", "+351", "🇵🇹"),
        CountryDialCode("AD", "Andorra", "+376", "🇦🇩"),
        CountryDialCode("FR", "Francia", "+33", "🇫🇷"),
        CountryDialCode("IT", "Italia", "+39", "🇮🇹"),
        CountryDialCode("DE", "Alemania", "+49", "🇩🇪"),
        CountryDialCode("GB", "Reino Unido", "+44", "🇬🇧"),
        CountryDialCode("MA", "Marruecos", "+212", "🇲🇦"),
        CountryDialCode("CO", "Colombia", "+57", "🇨🇴"),
        CountryDialCode("AR", "Argentina", "+54", "🇦🇷"),
        CountryDialCode("MX", "México", "+52", "🇲🇽"),
        CountryDialCode("US", "Estados Unidos", "+1", "🇺🇸")
    )

    val DEFAULT_DIAL_CODE: CountryDialCode = SUPPORTED_DIAL_CODES.first()

    private val E164_REGEX = Regex("^\\+[1-9][0-9]{6,14}$")
    private val SPAIN_PHONE_REGEX = Regex("^\\+34[6789][0-9]{8}$")
    private val SPAIN_POSTAL_REGEX = Regex("^[0-5][0-9]{4}$")
    private val OTP_REGEX = Regex("^[0-9]{6}$")

    fun normalizePhoneToE164(dialCode: String, rawLocalNumber: String): String {
        val cleanDial = dialCode.trim().let { if (it.startsWith("+")) it else "+$it" }
        val digitsOnly = rawLocalNumber.filter { it.isDigit() }
        return "$cleanDial$digitsOnly"
    }

    fun isValidPhoneForDialCode(dialCode: String, rawLocalNumber: String): Boolean {
        val e164 = normalizePhoneToE164(dialCode, rawLocalNumber)
        return if (dialCode.trim() == "+34") {
            SPAIN_PHONE_REGEX.matches(e164)
        } else {
            E164_REGEX.matches(e164)
        }
    }

    fun isValidOtpCode(code: String): Boolean = OTP_REGEX.matches(code.trim())

    fun isValidSpanishPostalCode(postalCode: String): Boolean =
        SPAIN_POSTAL_REGEX.matches(postalCode.trim())

    fun isWithinSpainBounds(lat: Double, lng: Double): Boolean =
        lat in 27.0..44.5 && lng in -19.0..5.0

    fun formatEuros(cents: Long): String {
        val localeEs = Locale.Builder().setLanguage("es").setRegion("ES").build()
        val formatter = NumberFormat.getCurrencyInstance(localeEs)
        return formatter.format(cents / 100.0)
    }

    fun formatDistanceKm(distanceKm: Double?): String {
        if (distanceKm == null) return "—"
        return if (distanceKm < 1.0) {
            "${(distanceKm * 1000).toInt()} m"
        } else {
            String.format(Locale.Builder().setLanguage("es").setRegion("ES").build(), "%.1f km", distanceKm)
        }
    }

    fun computeHaversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return round(earthRadiusKm * c * 100.0) / 100.0
    }

    fun isGpsFresh(
        updatedAtMs: Long,
        nowMs: Long,
        staleMaxAgeSeconds: Long = 120L
    ): Boolean {
        if (updatedAtMs <= 0L) return false
        return (nowMs - updatedAtMs) <= staleMaxAgeSeconds * 1000L
    }

    fun calculatePricing(
        selectedServices: List<BarberService>,
        mode: ServiceMode,
        settings: PlatformSettings
    ): ClientPricingBreakdown {
        val subtotal = selectedServices.sumOf { it.basePriceCents }
        val duration = selectedServices.sumOf { it.durationMinutes }
        val homeFee = if (mode == ServiceMode.HOME && subtotal > 0L) settings.homeServiceFeeCents else 0L
        return ClientPricingBreakdown(
            subtotalCents = subtotal,
            homeFeeCents = homeFee,
            totalCents = subtotal + homeFee,
            estimatedDurationMinutes = duration,
            currency = settings.defaultCurrency
        )
    }

    /**
     * Strict customer-facing barber discovery pipeline:
     * NEVER displays pending, rejected, suspended, offline, or unavailable barbers (when online required).
     */
    fun filterAndEnrichBarbers(
        barbers: List<BarberProfile>,
        liveLocations: Map<String, LiveBarberLocation>,
        routeMatches: Map<String, NearbyBarberMatch>,
        services: List<BarberService>,
        favoriteBarberIds: Set<String>,
        customerLat: Double?,
        customerLng: Double?,
        filter: BarberFilterState,
        nowMs: Long,
        staleMaxAgeSeconds: Long = 120L
    ): List<EnrichedBarberCard> {
        val serviceById = services.associateBy { it.id }
        val normalizedQuery = filter.searchQuery.trim().lowercase()

        return barbers.mapNotNull { barber ->
            // Mandatory visibility guard: never expose unapproved, suspended, rejected, or disconnected barbers
            if (BarberApprovalStatus.fromRaw(barber.approvalStatus) != BarberApprovalStatus.APPROVED) {
                return@mapNotNull null
            }
            val liveLoc = liveLocations[barber.id]?.takeIf {
                it.online &&
                    it.approvalStatus == BarberApprovalStatus.APPROVED.name &&
                    isGpsFresh(it.updatedAtMs, nowMs, staleMaxAgeSeconds)
            }

            val isOnlineNow = barber.online || (liveLoc?.online == true)
            if (!isOnlineNow) return@mapNotNull null
            if (filter.availableOnly && !(barber.available || (liveLoc?.available == true))) {
                return@mapNotNull null
            }
            if (!barber.serviceModes.contains(filter.serviceMode.name)) {
                return@mapNotNull null
            }

            val offeredServices = barber.serviceIds.mapNotNull { serviceById[it] }
            if (filter.selectedServiceId != null && !barber.serviceIds.contains(filter.selectedServiceId)) {
                return@mapNotNull null
            }

            val serverStartingPrice = offeredServices.minOfOrNull { it.basePriceCents }
                ?: barber.startingPriceCents
            if (filter.maxPriceEuros != null) {
                val maxCents = filter.maxPriceEuros * 100L
                if (serverStartingPrice == null || serverStartingPrice > maxCents) {
                    return@mapNotNull null
                }
            }

            if (barber.ratingAvg < filter.minRating) {
                return@mapNotNull null
            }

            val routeMatch = routeMatches[barber.id]
            val barberLat = liveLoc?.lat ?: routeMatch?.lat ?: barber.baseLat
            val barberLng = liveLoc?.lng ?: routeMatch?.lng ?: barber.baseLng
            val distanceKm = routeMatch?.distanceKm ?: if (
                customerLat != null && customerLng != null && barberLat != null && barberLng != null
            ) {
                computeHaversineKm(customerLat, customerLng, barberLat, barberLng)
            } else {
                null
            }

            if (distanceKm != null && distanceKm > filter.maxDistanceKm) {
                return@mapNotNull null
            }

            if (normalizedQuery.isNotEmpty()) {
                val nameMatches = barber.displayName.lowercase().contains(normalizedQuery)
                val bioMatches = barber.bio?.lowercase()?.contains(normalizedQuery) == true
                val serviceMatches = offeredServices.any {
                    it.name.lowercase().contains(normalizedQuery)
                }
                if (!nameMatches && !bioMatches && !serviceMatches) {
                    return@mapNotNull null
                }
            }

            EnrichedBarberCard(
                profile = barber,
                liveLocation = liveLoc,
                distanceKm = distanceKm,
                // ETA is ONLY populated when a real route calculation exists from the backend
                etaMinutes = routeMatch?.etaMinutes,
                startingPriceCents = serverStartingPrice,
                offeredServices = offeredServices,
                favorite = favoriteBarberIds.contains(barber.id)
            )
        }.sortedWith(
            compareBy<EnrichedBarberCard>(
                { it.distanceKm ?: Double.MAX_VALUE },
                { -it.profile.ratingAvg }
            )
        )
    }

    fun canCancelBooking(booking: Booking): Boolean {
        val status = BookingStatus.fromRaw(booking.status)
        return !status.isTerminal()
    }

    fun canReviewBooking(booking: Booking, alreadyReviewedBookingIds: Set<String>): Boolean {
        val status = BookingStatus.fromRaw(booking.status)
        return status == BookingStatus.COMPLETED &&
            !booking.barberId.isNullOrBlank() &&
            !alreadyReviewedBookingIds.contains(booking.id)
    }

    fun trackingStepIndex(status: BookingStatus): Int = when (status) {
        BookingStatus.REQUESTED, BookingStatus.SEARCHING -> 0
        BookingStatus.OFFERED -> 1
        BookingStatus.ACCEPTED -> 2
        BookingStatus.BARBER_EN_ROUTE -> 3
        BookingStatus.ARRIVED -> 4
        BookingStatus.IN_SERVICE -> 5
        BookingStatus.COMPLETED -> 6
        BookingStatus.CANCELLED, BookingStatus.EXPIRED -> -1
    }
}
