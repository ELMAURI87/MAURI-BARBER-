package com.mauridev.mauribarberpro

import com.google.firebase.Timestamp
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.HeartbeatHealth
import com.mauridev.mauribarberpro.data.model.PaymentRecord
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ProDomainTest {

    @Test
    fun approvalGating_blocksPendingRejectedAndSuspendedAccounts() {
        assertFalse(ProDomainLogic.canReceiveRequests("PENDING"))
        assertFalse(ProDomainLogic.canReceiveRequests("REJECTED"))
        assertFalse(ProDomainLogic.canReceiveRequests("SUSPENDED"))
        assertTrue(ProDomainLogic.canReceiveRequests("APPROVED"))

        assertTrue(ProDomainLogic.canGoAvailable("APPROVED", availabilityPaused = false))
        assertFalse(ProDomainLogic.canGoAvailable("APPROVED", availabilityPaused = true))
        assertFalse(ProDomainLogic.canGoAvailable("PENDING", availabilityPaused = false))
    }

    @Test
    fun gpsCadence_adaptsBetweenIdle30sAndEnRoute7s() {
        assertEquals(30_000L, ProDomainLogic.computeLocationIntervalMs(isEnRoute = false))
        assertEquals(7_000L, ProDomainLogic.computeLocationIntervalMs(isEnRoute = true))
        assertTrue(ProDomainLogic.computeLocationMinIntervalMs(isEnRoute = true) in 5_000L..10_000L)
    }

    @Test
    fun heartbeatHealth_toleratesBriefNetworkLossAndExpiresAfterTimeout() {
        val now = 1_750_000_000_000L

        // Idle when tracking disabled
        assertEquals(
            HeartbeatHealth.IDLE,
            ProDomainLogic.evaluateHeartbeat(false, now - 5_000L, now, true)
        )

        // Healthy when connected and recent publish (< 45s)
        assertEquals(
            HeartbeatHealth.HEALTHY,
            ProDomainLogic.evaluateHeartbeat(true, now - 20_000L, now, true)
        )

        // Brief network loss (25s old) -> RECONNECTING (does NOT mark expired/offline prematurely)
        assertEquals(
            HeartbeatHealth.RECONNECTING,
            ProDomainLogic.evaluateHeartbeat(true, now - 25_000L, now, false)
        )

        // Delay between 45s and 120s -> RECONNECTING
        assertEquals(
            HeartbeatHealth.RECONNECTING,
            ProDomainLogic.evaluateHeartbeat(true, now - 70_000L, now, true)
        )

        // Over 120s without heartbeat -> EXPIRED
        assertEquals(
            HeartbeatHealth.EXPIRED,
            ProDomainLogic.evaluateHeartbeat(true, now - 135_000L, now, false)
        )
    }

    @Test
    fun scheduleOverlap_preventsDoubleBookingAndBlockedSlotCollisions() {
        val base = 1_760_000_000_000L
        val existingWindows = listOf(
            // 10:00 to 11:00
            base to (base + 60 * 60_000L)
        )

        // Exact overlap -> blocked
        assertTrue(
            ProDomainLogic.hasScheduleOverlap(
                candidateStartMs = base + 30 * 60_000L,
                candidateEndMs = base + 90 * 60_000L,
                occupiedWindows = existingWindows,
                turnaroundBufferMinutes = 15
            )
        )

        // Starts only 5 min after end -> blocked by 15 min buffer
        assertTrue(
            ProDomainLogic.hasScheduleOverlap(
                candidateStartMs = base + 65 * 60_000L,
                candidateEndMs = base + 95 * 60_000L,
                occupiedWindows = existingWindows,
                turnaroundBufferMinutes = 15
            )
        )

        // Starts 30 min after end -> allowed
        assertFalse(
            ProDomainLogic.hasScheduleOverlap(
                candidateStartMs = base + 90 * 60_000L,
                candidateEndMs = base + 120 * 60_000L,
                occupiedWindows = existingWindows,
                turnaroundBufferMinutes = 15
            )
        )
    }

    @Test
    fun dualBarberAcceptanceGuard_blocksAlreadyAcceptedOrExpiredOffers() {
        val now = System.currentTimeMillis()
        val validOffer = BookingRecord(
            id = "bk_1",
            status = "offered",
            barberId = null,
            currentOfferBarberId = "barber_A",
            offerExpiresAt = Timestamp(Date(now + 30_000L))
        )
        assertTrue(ProDomainLogic.canAttemptOfferAccept(validOffer, "barber_A", now))
        assertFalse(ProDomainLogic.canAttemptOfferAccept(validOffer, "barber_B", now))

        val alreadyAccepted = validOffer.copy(status = "accepted", barberId = "barber_A")
        assertFalse(ProDomainLogic.canAttemptOfferAccept(alreadyAccepted, "barber_B", now))

        val expiredOffer = validOffer.copy(offerExpiresAt = Timestamp(Date(now - 5_000L)))
        assertFalse(ProDomainLogic.canAttemptOfferAccept(expiredOffer, "barber_A", now))
    }

    @Test
    fun fiveStepJobTransitions_enforceStrictSequentialLifecycle() {
        assertTrue(ProDomainLogic.canTransitionJobStatus("offered", "accepted"))
        assertTrue(ProDomainLogic.canTransitionJobStatus("accepted", "barber_en_route"))
        assertTrue(ProDomainLogic.canTransitionJobStatus("barber_en_route", "arrived"))
        assertTrue(ProDomainLogic.canTransitionJobStatus("arrived", "in_service"))
        assertTrue(ProDomainLogic.canTransitionJobStatus("in_service", "completed"))

        assertFalse(ProDomainLogic.canTransitionJobStatus("accepted", "completed"))
        assertFalse(ProDomainLogic.canTransitionJobStatus("completed", "in_service"))
    }

    @Test
    fun earningsAggregation_usesOnlyConfirmedBackendPayments() {
        val now = System.currentTimeMillis()
        val payments = listOf(
            PaymentRecord(
                id = "p1",
                method = "CASH",
                status = "CASH_CONFIRMED",
                amountCents = 2500,
                commissionCents = 375,
                barberNetCents = 2125,
                createdAt = Timestamp(Date(now - 10_000L))
            ),
            PaymentRecord(
                id = "p2",
                method = "CARD",
                status = "SUCCEEDED",
                amountCents = 3000,
                commissionCents = 450,
                barberNetCents = 2550,
                createdAt = Timestamp(Date(now - 20_000L))
            ),
            // Unconfirmed / failed payments MUST be excluded
            PaymentRecord(
                id = "p3",
                method = "CARD",
                status = "PENDING",
                amountCents = 5000,
                commissionCents = 750,
                barberNetCents = 4250,
                createdAt = Timestamp(Date(now - 5_000L))
            ),
            PaymentRecord(
                id = "p4",
                method = "CARD",
                status = "REFUNDED",
                amountCents = 2000,
                commissionCents = 300,
                barberNetCents = 1700,
                createdAt = Timestamp(Date(now - 5_000L))
            )
        )

        val summary = ProDomainLogic.aggregateConfirmedEarnings(payments, now)
        assertEquals(2, summary.completedServicesCount)
        assertEquals(2125L, summary.cashNetCents)
        assertEquals(2550L, summary.onlineNetCents)
        assertEquals(825L, summary.totalCommissionCents)
        assertEquals(4675L, summary.totalNetCents)
        assertEquals(4675L, summary.dailyNetCents)
    }

    @Test
    fun phoneAndGeoHelpers_validateSpainPhonesAndComputeRealisticDistances() {
        val e164 = ProDomainLogic.buildE164Phone("+34", "612 345 678")
        assertEquals("+34612345678", e164)
        assertTrue(ProDomainLogic.isValidE164Phone(e164))
        assertTrue(ProDomainLogic.isValidOtpCode("482910"))
        assertFalse(ProDomainLogic.isValidOtpCode("1234"))

        val geohash = ProDomainLogic.encodeGeohash(40.4168, -3.7038, 7)
        assertEquals(7, geohash.length)

        val km = ProDomainLogic.haversineKm(40.4168, -3.7038, 40.4321, -3.7034)
        assertTrue(km in 1.5..2.0)
        assertTrue(ProDomainLogic.estimateDrivingMinutes(km) >= 5)
    }
}
