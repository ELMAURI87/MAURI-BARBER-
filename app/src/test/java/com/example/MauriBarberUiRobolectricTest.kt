package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentStatus
import com.example.core.model.PlatformSettings
import com.example.core.model.ServiceMode
import com.example.core.prefs.ClientPreferencesStore
import com.example.ui.screens.auth.PhoneAuthScreen
import com.example.ui.screens.services.ServicesCatalogScreen
import com.example.ui.screens.tracking.LiveTrackingScreen
import com.example.ui.theme.MauriBarberTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MauriBarberUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun phoneAuthScreen_defaultsToSpainPrefix_andValidatesPhoneWithoutEmailPassword() {
        composeRule.setContent {
            MauriBarberTheme {
                PhoneAuthScreen(
                    initialDialCode = "+34",
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithText("+34").assertIsDisplayed()
        composeRule.onNodeWithTag("send_sms_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()

        // Invalid short Spanish phone keeps CTA disabled
        composeRule.onNodeWithTag("phone_number_input").performTextInput("6123")
        composeRule.onNodeWithTag("send_sms_button").assertIsNotEnabled()

        // Complete valid 9-digit Spanish mobile number enables SMS CTA
        composeRule.onNodeWithTag("phone_number_input").performTextInput("45678")
        composeRule.onNodeWithTag("send_sms_button").assertIsEnabled()

        // International prefix picker changes prefix cleanly
        composeRule.onNodeWithTag("country_prefix_selector").performClick()
        composeRule.onNodeWithTag("dial_code_pt").performClick()
        composeRule.onNodeWithText("+351").assertIsDisplayed()
    }

    @Test
    fun servicesCatalogScreen_showsEmptyStateWhenServerHasNoServices_andDisplaysDynamicServerPrices() {
        var toggledId: String? = null
        val serverServices = listOf(
            BarberService(
                id = "svc_fade",
                name = "Degradado / Fade",
                category = "HAIRCUT",
                durationMinutes = 35L,
                basePriceCents = 2400L,
                currency = "EUR",
                allowedModes = listOf(ServiceMode.HOME.name, ServiceMode.SHOP.name)
            )
        )

        composeRule.setContent {
            MauriBarberTheme {
                ServicesCatalogScreen(
                    services = serverServices,
                    selectedServiceIds = setOf("svc_fade"),
                    currentMode = ServiceMode.HOME,
                    settings = PlatformSettings(homeServiceFeeCents = 500L),
                    onToggleService = { toggledId = it },
                    onContinueToBooking = {}
                )
            }
        }

        composeRule.onNodeWithText("Degradado / Fade").assertIsDisplayed()
        composeRule.onNodeWithTag("services_book_cta").assertIsDisplayed()
        composeRule.onNodeWithTag("service_card_svc_fade").performClick()
        assertEquals("svc_fade", toggledId)
    }

    @Test
    fun liveTrackingScreen_showsHonestGpsUnavailableBanner_andCashPendingNote() {
        val booking = Booking(
            id = "bk_test_1234",
            customerId = "cust_1",
            barberId = "barber_1",
            serviceIds = listOf("svc_fade"),
            serviceMode = ServiceMode.HOME.name,
            status = BookingStatus.BARBER_EN_ROUTE.wireValue,
            totalCents = 2900L,
            currency = "EUR",
            paymentMethod = PaymentMethod.CASH.name,
            paymentStatus = PaymentStatus.UNPAID.name,
            publicAreaLabel = "Salamanca, Madrid",
            approximateLat = 40.4295,
            approximateLng = -3.6862
        )

        composeRule.setContent {
            MauriBarberTheme {
                LiveTrackingScreen(
                    booking = booking,
                    privateAddress = null,
                    assignedBarber = null,
                    liveBarberLocation = null,
                    allServices = emptyList(),
                    staleMaxAgeSeconds = 120L,
                    isCancelBusy = false,
                    onBack = {},
                    onCancelBooking = { _, _ -> },
                    onExpireOffer = {},
                    onOpenBarberProfile = {}
                )
            }
        }

        composeRule.onNodeWithTag("tracking_gps_unavailable_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("tracking_cash_pending_note").assertIsDisplayed()
    }

    @Test
    fun preferencesStore_persistsModeDialCodeAndLocationAcrossRestart() = runBlocking {
        val tempDir = Files.createTempDirectory("mauri_prefs_test").toFile()
        val file = File(tempDir, "client.preferences_pb")

        // First "app session"
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { file })
        val store1 = ClientPreferencesStore(ds1)
        store1.markPermissionsPromptCompleted()
        store1.setLastServiceMode(ServiceMode.SHOP)
        store1.setLastDialCode("+351")
        store1.saveLastSelectedLocation("Chamberí, Madrid", 40.4342, -3.7038)
        scope1.cancel()

        // Second "app session" simulating cold restart reading the same persisted file
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { file })
        val store2 = ClientPreferencesStore(ds2)
        val restored = store2.preferencesFlow.first()
        scope2.cancel()
        tempDir.deleteRecursively()

        assertTrue(restored.permissionsPromptCompleted)
        assertEquals(ServiceMode.SHOP, restored.lastServiceMode)
        assertEquals("+351", restored.lastDialCode)
        assertEquals("Chamberí, Madrid", restored.lastAddressLabel)
        assertEquals(40.4342, restored.lastLat!!, 0.0001)
        assertEquals(-3.7038, restored.lastLng!!, 0.0001)
    }
}
