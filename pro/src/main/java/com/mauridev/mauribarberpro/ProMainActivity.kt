package com.mauridev.mauribarberpro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mauridev.mauribarberpro.data.model.ProSubScreen
import com.mauridev.mauribarberpro.data.model.ProTab
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.screens.ProActiveJobScreen
import com.mauridev.mauribarberpro.ui.screens.ProAgendaScreen
import com.mauridev.mauribarberpro.ui.screens.ProApprovalGateScreen
import com.mauridev.mauribarberpro.ui.screens.ProAuthScreen
import com.mauridev.mauribarberpro.ui.screens.ProEarningsScreen
import com.mauridev.mauribarberpro.ui.screens.ProHomeRadarScreen
import com.mauridev.mauribarberpro.ui.screens.ProLegalScreen
import com.mauridev.mauribarberpro.ui.screens.ProNotificationsScreen
import com.mauridev.mauribarberpro.ui.screens.ProPortfolioScreen
import com.mauridev.mauribarberpro.ui.screens.ProProfileScreen
import com.mauridev.mauribarberpro.ui.screens.ProRegistrationScreen
import com.mauridev.mauribarberpro.ui.screens.ProReviewsScreen
import com.mauridev.mauribarberpro.ui.screens.ProServicesPricingScreen
import com.mauridev.mauribarberpro.ui.screens.ProSupportScreen
import com.mauridev.mauribarberpro.ui.theme.MauriBarberProTheme
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.viewmodel.ProAppViewModel
import com.mauridev.mauribarberpro.update.ProUpdatePrompt

class ProMainActivity : ComponentActivity() {

    private var viewModel: ProAppViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (FirebaseRuntime.isConfigured) {
            viewModel = ViewModelProvider(this)[ProAppViewModel::class.java]
        }
        dispatchIntentDeepLink(intent)

        setContent {
            MauriBarberProTheme {
                Box {
                    val readyViewModel = viewModel
                    if (readyViewModel != null) {
                        ProAppRoot(viewModel = readyViewModel)
                    } else {
                        FirebaseConfigurationRequiredScreen()
                    }
                    ProUpdatePrompt()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIntentDeepLink(intent)
    }

    private fun dispatchIntentDeepLink(intent: Intent?) {
        val bookingId = intent?.getStringExtra(EXTRA_OPEN_BOOKING_ID)
        val type = intent?.getStringExtra(EXTRA_NOTIFICATION_TYPE)
        if (!bookingId.isNullOrBlank()) {
            viewModel?.handleIncomingDeepLink(bookingId, type)
        }
    }

    companion object {
        const val EXTRA_OPEN_BOOKING_ID = "extra_open_booking_id"
        const val EXTRA_NOTIFICATION_TYPE = "extra_notification_type"
    }
}

@Composable
private fun FirebaseConfigurationRequiredScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(ProObsidian).padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "Configuración pendiente\n\nEsta APK PRO no contiene el google-services.json de " +
                "com.mauridev.mauribarberpro. Genera una nueva build desde CI con el secreto Firebase " +
                "correspondiente. No se han usado datos ficticios.",
            color = ProGold,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun ProAppRoot(viewModel: ProAppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // 1. Loading auth state
    if (!state.authInitialized) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ProObsidian),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = ProGold)
        }
        return
    }

    // 2. Unauthenticated -> Phone Auth SMS + OTP
    if (state.currentUser == null) {
        ProAuthScreen(
            dialCode = state.dialCode,
            isSendingSms = state.isSendingSms,
            isVerifyingOtp = state.isVerifyingOtp,
            verificationId = state.verificationId,
            errorMessage = state.authError,
            onDialCodeChange = viewModel::onDialCodeChange,
            onSendSms = viewModel::sendSmsVerification,
            onVerifyOtp = viewModel::verifySmsOtp,
            onResetOtp = viewModel::resetSmsFlow
        )
        return
    }

    // 3. Wait for barber profile snapshot
    if (!state.barberProfileLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ProObsidian),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = ProGold)
        }
        return
    }

    val barber = state.barberProfile

    // 4. Support screen accessible even from Approval Gate
    if (state.subScreen == ProSubScreen.Support) {
        ProSupportScreen(
            tickets = state.supportTickets,
            onCreateTicket = viewModel::createSupportTicket,
            onBack = viewModel::closeSubScreen
        )
        return
    }

    // 5. Registration / Profile Edit form
    if (barber == null || state.editingRegistration) {
        BackHandler(enabled = barber != null && state.editingRegistration) {
            viewModel.closeSubScreen()
        }
        ProRegistrationScreen(
            initialDraft = viewModel.buildRegistrationDraft(),
            servicesCatalog = state.servicesCatalog,
            isSubmitting = state.isSubmittingRegistration,
            isUploadingPhoto = state.isUploadingPhoto,
            errorMessage = state.authError,
            onUploadAvatar = viewModel::uploadAvatar,
            onUploadPortfolio = viewModel::uploadPortfolioPhoto,
            onUploadVerificationDoc = viewModel::uploadVerificationDocument,
            onSubmitRegistration = viewModel::submitRegistration,
            onSignOut = {
                if (barber != null) viewModel.closeSubScreen()
                else viewModel.signOut()
            }
        )
        return
    }

    // 6. Strict Approval Gate: PENDING / REJECTED / SUSPENDED barbers cannot receive requests or publish GPS
    if (!ProDomainLogic.canReceiveRequests(barber.approvalStatus)) {
        ProApprovalGateScreen(
            barberProfile = barber,
            onEditProfile = { viewModel.openSubScreen(ProSubScreen.ProfileEdit) },
            onOpenSupport = { viewModel.openSubScreen(ProSubScreen.Support) },
            onSignOut = viewModel::signOut
        )
        return
    }

    // 7. Fullscreen Active Service & Turn-by-Turn Navigation screen when opened
    val activeToShow = state.activeBookingIdInView?.let { id ->
        state.bookings.firstOrNull { it.id == id && it.status in ProDomainLogic.ACTIVE_JOB_STATUSES }
    }
    if (activeToShow != null) {
        ProActiveJobScreen(
            booking = activeToShow,
            privateAddress = state.activePrivateAddress,
            customerLiveCoord = state.customerLiveCoord,
            telemetry = state.telemetry,
            isBusy = state.isUpdatingJob,
            onBack = viewModel::closeActiveJobView,
            onMarkEnRoute = viewModel::markEnRoute,
            onMarkArrived = viewModel::markArrived,
            onStartService = viewModel::startService,
            onCompleteBooking = viewModel::completeBooking,
            onCancelBooking = viewModel::cancelBooking
        )
        return
    }

    // 8. Secondary Profile Sub-screens
    if (state.subScreen != ProSubScreen.None) {
        BackHandler { viewModel.closeSubScreen() }
    }
    when (state.subScreen) {
        ProSubScreen.PortfolioGallery -> {
            ProPortfolioScreen(
                portfolioUrls = barber.portfolioUrls,
                isUploading = state.isUploadingPhoto,
                onUploadPhoto = { uri -> viewModel.uploadPortfolioPhoto(uri) },
                onRemovePhoto = viewModel::removePortfolioPhoto,
                onBack = viewModel::closeSubScreen
            )
            return
        }
        ProSubScreen.ServicesPricing -> {
            ProServicesPricingScreen(
                barberProfile = barber,
                servicesCatalog = state.servicesCatalog,
                onSaveServices = viewModel::saveServicesAndPricing,
                onBack = viewModel::closeSubScreen
            )
            return
        }
        ProSubScreen.Notifications -> {
            ProNotificationsScreen(
                notifications = state.notifications,
                onMarkRead = viewModel::markNotificationRead,
                onBack = viewModel::closeSubScreen
            )
            return
        }
        ProSubScreen.Reviews -> {
            ProReviewsScreen(
                ratingAvg = barber.ratingAvg,
                reviews = state.reviews,
                onBack = viewModel::closeSubScreen
            )
            return
        }
        ProSubScreen.Legal -> {
            ProLegalScreen(onBack = viewModel::closeSubScreen)
            return
        }
        else -> Unit
    }

    // 9. Main Approved Professional Adaptive Shell (NavigationBar on Compact, NavigationRail on Expanded)
    val navItems: List<Pair<ProTab, ImageVector>> = listOf(
        ProTab.RADAR to Icons.Filled.Radar,
        ProTab.AGENDA to Icons.Filled.CalendarMonth,
        ProTab.EARNINGS to Icons.Filled.AccountBalanceWallet,
        ProTab.PROFILE to Icons.Filled.Person
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ProObsidian,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = ProSurfaceDark) {
                        navItems.forEach { (tab, icon) ->
                            NavigationBarItem(
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ProSurfaceDark) {
                        navItems.forEach { (tab, icon) ->
                            NavigationRailItem(
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (state.selectedTab) {
                        ProTab.RADAR -> ProHomeRadarScreen(
                            barberProfile = barber,
                            telemetry = state.telemetry,
                            previewLat = state.previewLat,
                            previewLng = state.previewLng,
                            earningsSummary = state.earningsSummary,
                            incomingOffer = state.topIncomingOffer,
                            activeBooking = state.activeBooking,
                            settings = state.settings,
                            isTogglingAvailability = state.isTogglingAvailability,
                            isRespondingOffer = state.isRespondingOffer,
                            onToggleAvailability = viewModel::toggleAvailability,
                            onTogglePause = viewModel::togglePauseAvailability,
                            onAcceptOffer = viewModel::acceptOffer,
                            onRejectOffer = viewModel::rejectOffer,
                            onExpireOffer = viewModel::expireOffer,
                            onOpenActiveJob = {
                                state.activeBooking?.let { viewModel.openActiveJob(it.id) }
                            },
                            onOpenRadiusSettings = { viewModel.selectTab(ProTab.PROFILE) },
                            onRefreshMyLocation = viewModel::refreshPreviewLocation
                        )

                        ProTab.AGENDA -> ProAgendaScreen(
                            barberProfile = barber,
                            bookings = state.bookings,
                            blockedSlots = state.blockedSlots,
                            onOpenBooking = { bk ->
                                if (bk.status in ProDomainLogic.ACTIVE_JOB_STATUSES) {
                                    viewModel.openActiveJob(bk.id)
                                }
                            },
                            onAddBlockedSlot = viewModel::addBlockedSlot,
                            onDeleteBlockedSlot = viewModel::deleteBlockedSlot,
                            onSaveWeeklySchedule = viewModel::saveWeeklySchedule
                        )

                        ProTab.EARNINGS -> ProEarningsScreen(
                            summary = state.earningsSummary,
                            payments = state.payments
                        )

                        ProTab.PROFILE -> ProProfileScreen(
                            barberProfile = barber,
                            unreadNotificationsCount = state.notifications.count { !it.read },
                            reviewsCount = state.reviews.size,
                            onUpdateRadiusKm = viewModel::updateRadiusKm,
                            onTogglePause = viewModel::togglePauseAvailability,
                            onNavigateSubScreen = viewModel::openSubScreen,
                            onSignOut = viewModel::signOut,
                            onDeleteAccount = viewModel::deleteAccount
                        )
                    }
                }
            }
        }
    }
}
