package com.mauridev.mauribarberpro.domain

import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.HeartbeatHealth
import com.mauridev.mauribarberpro.data.model.PaymentRecord
import com.mauridev.mauribarberpro.data.model.ProEarningsSummary
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object ProDomainLogic {

    private val E164_REGEX = Regex("^\\+[1-9][0-9]{6,14}$")
    private val OTP_REGEX = Regex("^[0-9]{6}$")
    private const val GEOHASH_BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"

    // Adaptive GPS tracking intervals (compliant, battery-efficient, accurate during transit)
    const val IDLE_AVAILABLE_INTERVAL_MS = 30_000L
    const val IDLE_AVAILABLE_MIN_INTERVAL_MS = 20_000L
    const val EN_ROUTE_INTERVAL_MS = 7_000L
    const val EN_ROUTE_MIN_INTERVAL_MS = 5_000L

    // Heartbeat thresholds so short network blips never mark a barber offline prematurely
    const val HEARTBEAT_GRACE_MS = 45_000L
    const val HEARTBEAT_EXPIRE_MS = 120_000L

    val ACTIVE_JOB_STATUSES = setOf("accepted", "barber_en_route", "arrived", "in_service")
    val EN_ROUTE_STATUSES = setOf("accepted", "barber_en_route")
    val CONFIRMED_PAYMENT_STATUSES = setOf("SUCCEEDED", "CASH_CONFIRMED")

    private val ALLOWED_PRO_TRANSITIONS: Map<String, Set<String>> = mapOf(
        "offered" to setOf("accepted", "searching", "expired", "cancelled"),
        "accepted" to setOf("barber_en_route", "cancelled"),
        "barber_en_route" to setOf("arrived", "cancelled"),
        "arrived" to setOf("in_service", "cancelled"),
        "in_service" to setOf("completed", "cancelled")
    )

    fun buildE164Phone(dialCode: String, nationalNumber: String): String {
        val cleanDial = dialCode.trim().let { if (it.startsWith("+")) it else "+$it" }
            .filterIndexed { index, c -> index == 0 || c.isDigit() }
        val digits = nationalNumber.filter { it.isDigit() }
        return "$cleanDial$digits"
    }

    fun isValidE164Phone(e164: String): Boolean = E164_REGEX.matches(e164.trim())

    fun isValidOtpCode(code: String): Boolean = OTP_REGEX.matches(code.trim())

    fun formatEuro(cents: Long): String {
        val nf = NumberFormat.getCurrencyInstance(Locale("es", "ES"))
        return nf.format(cents / 100.0)
    }

    fun formatEuro(cents: Int): String = formatEuro(cents.toLong())

    fun formatDateTimeEs(epochMs: Long): String {
        if (epochMs <= 0L) return "Ahora"
        val fmt = SimpleDateFormat("EEE d MMM · HH:mm", Locale("es", "ES"))
        return fmt.format(Date(epochMs)).replaceFirstChar { it.uppercase() }
    }

    fun formatTimeEs(epochMs: Long): String {
        if (epochMs <= 0L) return "--:--"
        return SimpleDateFormat("HH:mm", Locale("es", "ES")).format(Date(epochMs))
    }

    fun canReceiveRequests(approvalStatus: String): Boolean = approvalStatus == "APPROVED"

    fun canGoAvailable(approvalStatus: String, availabilityPaused: Boolean): Boolean =
        approvalStatus == "APPROVED" && !availabilityPaused

    fun approvalStatusLabelEs(status: String): String = when (status) {
        "APPROVED" -> "Cuenta verificada"
        "PENDING" -> "Pendiente de verificación"
        "REJECTED" -> "Verificación rechazada"
        "SUSPENDED" -> "Cuenta suspendida"
        else -> status
    }

    fun bookingStatusLabelEs(status: String): String = when (status) {
        "requested" -> "Solicitada"
        "searching" -> "Buscando"
        "offered" -> "Nueva solicitud"
        "accepted" -> "Solicitud aceptada"
        "barber_en_route" -> "En camino"
        "arrived" -> "He llegado"
        "in_service" -> "Servicio iniciado"
        "completed" -> "Servicio finalizado"
        "cancelled" -> "Cancelada"
        "expired" -> "Expirada"
        else -> status
    }

    fun canTransitionJobStatus(from: String, to: String): Boolean =
        ALLOWED_PRO_TRANSITIONS[from]?.contains(to) == true

    /**
     * Client-side precondition check mirroring the atomic backend `acceptBooking` transaction.
     * Ensures a booking already accepted by another barber or expired cannot be accepted.
     */
    fun canAttemptOfferAccept(
        booking: BookingRecord,
        barberUid: String,
        nowMs: Long
    ): Boolean {
        if (booking.status != "offered") return false
        if (booking.barberId != null && booking.barberId != barberUid) return false
        if (booking.currentOfferBarberId != barberUid) return false
        val expiresMs = booking.offerExpiresAt?.toDate()?.time
        if (expiresMs != null && nowMs >= expiresMs) return false
        return true
    }

    fun computeLocationIntervalMs(isEnRoute: Boolean): Long =
        if (isEnRoute) EN_ROUTE_INTERVAL_MS else IDLE_AVAILABLE_INTERVAL_MS

    fun computeLocationMinIntervalMs(isEnRoute: Boolean): Long =
        if (isEnRoute) EN_ROUTE_MIN_INTERVAL_MS else IDLE_AVAILABLE_MIN_INTERVAL_MS

    /**
     * Evaluates connection & heartbeat health without falsely disconnecting a barber
     * during brief mobile network hiccups (< HEARTBEAT_EXPIRE_MS).
     */
    fun evaluateHeartbeat(
        isTracking: Boolean,
        lastPublishedAtMs: Long,
        nowMs: Long,
        isNetworkConnected: Boolean
    ): HeartbeatHealth {
        if (!isTracking) return HeartbeatHealth.IDLE
        if (lastPublishedAtMs <= 0L) {
            return if (isNetworkConnected) HeartbeatHealth.HEALTHY else HeartbeatHealth.RECONNECTING
        }
        val ageMs = max(0L, nowMs - lastPublishedAtMs)
        return when {
            ageMs > HEARTBEAT_EXPIRE_MS -> HeartbeatHealth.EXPIRED
            !isNetworkConnected || ageMs > HEARTBEAT_GRACE_MS -> HeartbeatHealth.RECONNECTING
            else -> HeartbeatHealth.HEALTHY
        }
    }

    /**
     * Prevents overlapping calendar appointments and manually blocked time windows.
     */
    fun hasScheduleOverlap(
        candidateStartMs: Long,
        candidateEndMs: Long,
        occupiedWindows: List<Pair<Long, Long>>,
        turnaroundBufferMinutes: Int = 15
    ): Boolean {
        if (candidateEndMs <= candidateStartMs) return true
        val bufferMs = turnaroundBufferMinutes * 60_000L
        return occupiedWindows.any { (startMs, endMs) ->
            if (endMs <= startMs) false
            else candidateStartMs < (endMs + bufferMs) && (candidateEndMs + bufferMs) > startMs
        }
    }

    /**
     * Aggregates daily, weekly, monthly, cash, online, and platform commission totals
     * strictly from server-confirmed payment records.
     */
    fun aggregateConfirmedEarnings(
        payments: List<PaymentRecord>,
        nowMs: Long
    ): ProEarningsSummary {
        val confirmed = payments.filter { it.status in CONFIRMED_PAYMENT_STATUSES }
        if (confirmed.isEmpty()) return ProEarningsSummary()

        val startOfDayMs = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val startOfWeekMs = Calendar.getInstance().apply {
            timeInMillis = startOfDayMs
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }.timeInMillis

        val startOfMonthMs = Calendar.getInstance().apply {
            timeInMillis = startOfDayMs
            set(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis

        var daily = 0L
        var weekly = 0L
        var monthly = 0L
        var total = 0L
        var cash = 0L
        var online = 0L
        var commissions = 0L

        for (p in confirmed) {
            val net = p.barberNetCents.toLong()
            val comm = p.commissionCents.toLong()
            val ts = p.createdAt?.toDate()?.time ?: nowMs

            total += net
            commissions += comm
            if (p.method == "CASH") cash += net else online += net
            if (ts >= startOfDayMs) daily += net
            if (ts >= startOfWeekMs) weekly += net
            if (ts >= startOfMonthMs) monthly += net
        }

        return ProEarningsSummary(
            dailyNetCents = daily,
            weeklyNetCents = weekly,
            monthlyNetCents = monthly,
            totalNetCents = total,
            cashNetCents = cash,
            onlineNetCents = online,
            totalCommissionCents = commissions,
            completedServicesCount = confirmed.size
        )
    }

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return (r * c * 100.0).roundToInt() / 100.0
    }

    fun estimateDrivingMinutes(distanceKm: Double): Int {
        // Realistic urban Spain speed ~24 km/h + 3 min pickup buffer
        return max(3, ((distanceKm / 24.0) * 60.0 + 3.0).roundToInt())
    }

    fun encodeGeohash(lat: Double, lng: Double, precision: Int = 7): String {
        var latMin = -90.0
        var latMax = 90.0
        var lngMin = -180.0
        var lngMax = 180.0
        var isEven = true
        var bit = 0
        var ch = 0
        val hash = StringBuilder()

        while (hash.length < precision) {
            if (isEven) {
                val mid = (lngMin + lngMax) / 2.0
                if (lng >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    lngMin = mid
                } else {
                    lngMax = mid
                }
            } else {
                val mid = (latMin + latMax) / 2.0
                if (lat >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    latMin = mid
                } else {
                    latMax = mid
                }
            }
            isEven = !isEven
            if (bit < 4) {
                bit++
            } else {
                hash.append(GEOHASH_BASE32[ch])
                bit = 0
                ch = 0
            }
        }
        return hash.toString()
    }
}
