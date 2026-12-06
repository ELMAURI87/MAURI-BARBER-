package com.example

import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberApprovalStatus
import com.example.core.model.BarberFilterState
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.LiveBarberLocation
import com.example.core.model.NearbyBarberMatch
import com.example.core.model.PlatformSettings
import com.example.core.model.ServiceMode
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MauriBarberDomainTest {

    // 1. Registration: Phone (+34 default & international) and OTP validation
    @Test
    fun `default dial code is Spain +34 and validates Spanish mobile numbers`() {
        assertEquals("+34", MauriBarberDomainLogic.DEFAULT_DIAL_CODE.dialCode)
        assertTrue(MauriBarberDomainLogic.isValidPhoneForDialCode("+34", "612 345 678"))
        assertTrue(MauriBarberDomainLogic.isValidPhoneForDialCode("+34", "722111222"))
        assertTrue(MauriBarberDomainLogic.isValidPhoneForDialCode("+34", "910123456"))
        assertFalse(MauriBarberDomainLogic.isValidPhoneForDialCode("+34", "512345678"))
        assertFalse(MauriBarberDomainLogic.isValidPhoneForDialCode("+34", "61234"))
        assertEquals("+34612345678", MauriBarberDomainLogic.normalizePhoneToE164("+34", "612 345 678"))
    }

    @Test
    fun `validates international prefixes and 6 digit OTP codes`() {
        assertTrue(MauriBarberDomainLogic.isValidPhoneForDialCode("+33", "612345678"))
        assertTrue(MauriBarberDomainLogic.isValidPhoneForDialCode("+351", "912345678"))
        assertFalse(MauriBarberDomainLogic.isValidPhoneForDialCode("+33", "123"))

        assertTrue(MauriBarberDomainLogic.isValidOtpCode("123456"))
        assertFalse(MauriBarberDomainLogic.isValidOtpCode("12345"))
        assertFalse(MauriBarberDomainLogic.isValidOtpCode("12ab56"))
    }

    @Test
    fun `validates Spanish postal codes and geographic bounds`() {
        assertTrue(MauriBarberDomainLogic.isValidSpanishPostalCode("28013"))
        assertTrue(MauriBarberDomainLogic.isValidSpanishPostalCode("08001"))
        assertTrue(MauriBarberDomainLogic.isValidSpanishPostalCode("35001"))
        assertFalse(MauriBarberDomainLogic.isValidSpanishPostalCode("60000"))
        assertFalse(MauriBarberDomainLogic.isValidSpanishPostalCode("2801"))

        // Madrid & Canary Islands are inside Spain bounds
        assertTrue(MauriBarberDomainLogic.isWithinSpainBounds(40.4168, -3.7038))
        assertTrue(MauriBarberDomainLogic.isWithinSpainBounds(28.1235, -15.4363))
        assertFalse(MauriBarberDomainLogic.isWithinSpainBounds(51.5074, -0.1278))
    }

    // 2. Search & Discovery: Never exposes unapproved, pending, rejected, suspended, or offline barbers
    @Test
    fun `filterAndEnrichBarbers hides pending rejected suspended and offline barbers`() {
        val now = 1_700_000_000_000L
        val services = listOf(
            BarberService(id = "fade", name = "Degradado / Fade", basePriceCents = 2200L, durationMinutes = 35L),
            BarberService(id = "beard", name = "Arreglo de barba", basePriceCents = 1500L, durationMinutes = 20L)
        )
        val approvedOnline = BarberProfile(
            id = "b_ok",
            displayName = "Carlos Ruiz",
            approvalStatus = BarberApprovalStatus.APPROVED.name,
            online = true,
            available = true,
            serviceIds = listOf("fade", "beard"),
            serviceModes = listOf(ServiceMode.HOME.name),
            ratingAvg = 4.9,
            ratingCount = 34L,
            baseLat = 40.4200,
            baseLng = -3.7000
        )
        val pendingBarber = approvedOnline.copy(id = "b_pending", approvalStatus = BarberApprovalStatus.PENDING.name)
        val rejectedBarber = approvedOnline.copy(id = "b_rejected", approvalStatus = BarberApprovalStatus.REJECTED.name)
        val suspendedBarber = approvedOnline.copy(id = "b_suspended", approvalStatus = BarberApprovalStatus.SUSPENDED.name)
        val offlineBarber = approvedOnline.copy(id = "b_offline", online = false, available = false)
        val busyBarber = approvedOnline.copy(id = "b_busy", online = true, available = false)

        val result = MauriBarberDomainLogic.filterAndEnrichBarbers(
            barbers = listOf(approvedOnline, pendingBarber, rejectedBarber, suspendedBarber, offlineBarber, busyBarber),
            liveLocations = mapOf(
                "b_ok" to LiveBarberLocation(
                    barberId = "b_ok",
                    lat = 40.4200,
                    lng = -3.7000,
                    online = true,
                    available = true,
                    approvalStatus = BarberApprovalStatus.APPROVED.name,
                    updatedAtMs = now - 10_000L
                )
            ),
            routeMatches = mapOf(
                "b_ok" to NearbyBarberMatch(
                    barberId = "b_ok",
                    distanceKm = 1.2,
                    etaMinutes = 7,
                    distanceSource = "google_routes",
                    ratingAvg = 4.9,
                    maxRadiusKm = 10.0,
                    lat = 40.4200,
                    lng = -3.7000
                )
            ),
            services = services,
            favoriteBarberIds = setOf("b_ok"),
            customerLat = 40.4168,
            customerLng = -3.7038,
            filter = BarberFilterState(serviceMode = ServiceMode.HOME, availableOnly = true),
            nowMs = now
        )

        assertEquals(1, result.size)
        val card = result.first()
        assertEquals("b_ok", card.profile.id)
        assertEquals(1500L, card.startingPriceCents)
        assertEquals(7, card.etaMinutes)
        assertTrue(card.favorite)
    }

    @Test
    fun `filterAndEnrichBarbers applies price rating service distance filters and omits ETA without route`() {
        val now = 1_700_000_000_000L
        val services = listOf(
            BarberService(id = "classic", name = "Corte clásico", basePriceCents = 1800L, durationMinutes = 30L),
            BarberService(id = "vip", name = "Tratamiento VIP", basePriceCents = 5500L, durationMinutes = 60L)
        )
        val nearAffordable = BarberProfile(
            id = "b1",
            displayName = "Mateo",
            approvalStatus = BarberApprovalStatus.APPROVED.name,
            online = true,
            available = true,
            serviceIds = listOf("classic"),
            serviceModes = listOf(ServiceMode.HOME.name),
            ratingAvg = 4.7,
            baseLat = 40.4200,
            baseLng = -3.7038
        )
        val expensive = nearAffordable.copy(id = "b2", displayName = "Hugo", serviceIds = listOf("vip"))
        val lowRated = nearAffordable.copy(id = "b3", displayName = "Leo", ratingAvg = 3.2)
        val tooFar = nearAffordable.copy(id = "b4", displayName = "Pablo", baseLat = 41.3874, baseLng = 2.1686)

        val filtered = MauriBarberDomainLogic.filterAndEnrichBarbers(
            barbers = listOf(nearAffordable, expensive, lowRated, tooFar),
            liveLocations = emptyMap(),
            routeMatches = emptyMap(),
            services = services,
            favoriteBarberIds = emptySet(),
            customerLat = 40.4168,
            customerLng = -3.7038,
            filter = BarberFilterState(
                serviceMode = ServiceMode.HOME,
                maxPriceEuros = 25,
                minRating = 4.0,
                maxDistanceKm = 10.0,
                selectedServiceId = "classic"
            ),
            nowMs = now
        )

        assertEquals(listOf("b1"), filtered.map { it.profile.id })
        assertNull(filtered.first().etaMinutes)
    }

    // 3. Booking pricing calculation from server settings
    @Test
    fun `calculatePricing adds home fee only for HOME mode and uses server prices`() {
        val services = listOf(
            BarberService(id = "s1", name = "Corte", basePriceCents = 2000L, durationMinutes = 30L),
            BarberService(id = "s2", name = "Barba", basePriceCents = 1200L, durationMinutes = 20L)
        )
        val settings = PlatformSettings(homeServiceFeeCents = 600L, defaultCurrency = "EUR")

        val home = MauriBarberDomainLogic.calculatePricing(services, ServiceMode.HOME, settings)
        assertEquals(3200L, home.subtotalCents)
        assertEquals(600L, home.homeFeeCents)
        assertEquals(3800L, home.totalCents)
        assertEquals(50L, home.estimatedDurationMinutes)

        val shop = MauriBarberDomainLogic.calculatePricing(services, ServiceMode.SHOP, settings)
        assertEquals(3200L, shop.subtotalCents)
        assertEquals(0L, shop.homeFeeCents)
        assertEquals(3200L, shop.totalCents)
    }

    // 4. Booking acceptance, cancellation, review eligibility, and GPS freshness tracking
    @Test
    fun `tracking steps cancel and review rules follow booking lifecycle`() {
        assertEquals(0, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.SEARCHING))
        assertEquals(1, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.OFFERED))
        assertEquals(2, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.ACCEPTED))
        assertEquals(3, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.BARBER_EN_ROUTE))
        assertEquals(4, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.ARRIVED))
        assertEquals(5, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.IN_SERVICE))
        assertEquals(6, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.COMPLETED))
        assertEquals(-1, MauriBarberDomainLogic.trackingStepIndex(BookingStatus.CANCELLED))

        val acceptedBooking = Booking(id = "bk1", barberId = "b1", status = BookingStatus.ACCEPTED.wireValue)
        val completedBooking = Booking(id = "bk2", barberId = "b1", status = BookingStatus.COMPLETED.wireValue)

        assertTrue(MauriBarberDomainLogic.canCancelBooking(acceptedBooking))
        assertFalse(MauriBarberDomainLogic.canCancelBooking(completedBooking))

        assertFalse(MauriBarberDomainLogic.canReviewBooking(acceptedBooking, emptySet()))
        assertTrue(MauriBarberDomainLogic.canReviewBooking(completedBooking, emptySet()))
        assertFalse(MauriBarberDomainLogic.canReviewBooking(completedBooking, setOf("bk2")))

        val now = 1_700_000_000_000L
        assertTrue(MauriBarberDomainLogic.isGpsFresh(now - 30_000L, now, 120L))
        assertFalse(MauriBarberDomainLogic.isGpsFresh(now - 180_000L, now, 120L))
        assertFalse(MauriBarberDomainLogic.isGpsFresh(0L, now, 120L))
    }

    // 5. Persistence across cold restart via real Preferences DataStore file
    @Test
    fun `preferencesStore persists mode dial code and location across cold restart`() = kotlinx.coroutines.runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("mauri_domain_prefs").toFile()
        val file = java.io.File(tempDir, "client.preferences_pb")
        try {
            val scope1 = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
            )
            val ds1 = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                scope = scope1,
                produceFile = { file }
            )
            val store1 = com.example.core.prefs.ClientPreferencesStore(ds1)
            store1.markPermissionsPromptCompleted()
            store1.setLastServiceMode(ServiceMode.SHOP)
            store1.setLastDialCode("+351")
            store1.saveLastSelectedLocation("Chamberí, Madrid", 40.4342, -3.7038)
            scope1.cancel()

            val scope2 = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
            )
            val ds2 = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                scope = scope2,
                produceFile = { file }
            )
            val store2 = com.example.core.prefs.ClientPreferencesStore(ds2)
            val restored = store2.preferencesFlow.first()
            scope2.cancel()

            assertTrue(restored.permissionsPromptCompleted)
            assertEquals(ServiceMode.SHOP, restored.lastServiceMode)
            assertEquals("+351", restored.lastDialCode)
            assertEquals("Chamberí, Madrid", restored.lastAddressLabel)
            assertEquals(40.4342, restored.lastLat!!, 0.0001)
            assertEquals(-3.7038, restored.lastLng!!, 0.0001)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
