package com.mauridev.mauribarberpro.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import com.mauridev.mauribarberpro.data.auth.ProAuthManager
import com.mauridev.mauribarberpro.data.auth.ProSmsResult
import com.mauridev.mauribarberpro.data.model.BarberPayoutStatus
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.BarberRegistrationDraft
import com.mauridev.mauribarberpro.data.model.BlockedTimeSlot
import com.mauridev.mauribarberpro.data.model.BookingPrivateAddress
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.CustomerLiveCoord
import com.mauridev.mauribarberpro.data.model.LocationTelemetryState
import com.mauridev.mauribarberpro.data.model.NotificationRecord
import com.mauridev.mauribarberpro.data.model.PaymentRecord
import com.mauridev.mauribarberpro.data.model.PlatformSettings
import com.mauridev.mauribarberpro.data.model.ProEarningsSummary
import com.mauridev.mauribarberpro.data.model.ProSubScreen
import com.mauridev.mauribarberpro.data.model.ProTab
import com.mauridev.mauribarberpro.data.model.ReviewRecord
import com.mauridev.mauribarberpro.data.model.ServiceItem
import com.mauridev.mauribarberpro.data.model.SupportTicketRecord
import com.mauridev.mauribarberpro.data.model.UserProfile
import com.mauridev.mauribarberpro.data.repository.ProBackendClient
import com.mauridev.mauribarberpro.data.repository.ProPreferencesStore
import com.mauridev.mauribarberpro.data.repository.ProRealtimeLocationRepo
import com.mauridev.mauribarberpro.data.repository.ProRepository
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.service.ProLocationTrackingService
import com.mauridev.mauribarberpro.service.ProLocationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class ProUiState(
    val authInitialized: Boolean = false,
    val currentUser: FirebaseUser? = null,
    val userProfile: UserProfile? = null,
    val barberProfile: BarberProfile? = null,
    val barberProfileLoaded: Boolean = false,
    val payoutStatus: BarberPayoutStatus? = null,
    val servicesCatalog: List<ServiceItem> = emptyList(),
    val settings: PlatformSettings = PlatformSettings(),
    val incomingOffers: List<BookingRecord> = emptyList(),
    val bookings: List<BookingRecord> = emptyList(),
    val activeBookingIdInView: String? = null,
    val activePrivateAddress: BookingPrivateAddress? = null,
    val customerLiveCoord: CustomerLiveCoord? = null,
    val blockedSlots: List<BlockedTimeSlot> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val earningsSummary: ProEarningsSummary = ProEarningsSummary(),
    val reviews: List<ReviewRecord> = emptyList(),
    val notifications: List<NotificationRecord> = emptyList(),
    val supportTickets: List<SupportTicketRecord> = emptyList(),
    val telemetry: LocationTelemetryState = LocationTelemetryState(),
    val previewLat: Double? = null,
    val previewLng: Double? = null,
    val selectedTab: ProTab = ProTab.RADAR,
    val subScreen: ProSubScreen = ProSubScreen.None,
    val editingRegistration: Boolean = false,
    // Auth state
    val dialCode: String = "+34",
    val verificationId: String? = null,
    val isSendingSms: Boolean = false,
    val isVerifyingOtp: Boolean = false,
    val authError: String? = null,
    // Operation spinners & messages
    val isSubmittingRegistration: Boolean = false,
    val isUploadingPhoto: Boolean = false,
    val isTogglingAvailability: Boolean = false,
    val isRespondingOffer: Boolean = false,
    val isUpdatingJob: Boolean = false,
    val isOpeningStripe: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeBooking: BookingRecord?
        get() {
            val preferred = activeBookingIdInView?.let { id -> bookings.firstOrNull { it.id == id } }
            if (preferred != null && preferred.status in ProDomainLogic.ACTIVE_JOB_STATUSES) return preferred
            return bookings.firstOrNull { it.status in ProDomainLogic.ACTIVE_JOB_STATUSES }
        }

    val topIncomingOffer: BookingRecord?
        get() = incomingOffers.firstOrNull { it.status == "offered" }
}

class ProAppViewModel(application: Application) : AndroidViewModel(application) {

    private val authManager = ProAuthManager()
    private val repository = ProRepository(application)
    private val backendClient = ProBackendClient()
    private val rtdbRepo = ProRealtimeLocationRepo()
    private val prefsStore = ProPreferencesStore(application)

    private val _uiState = MutableStateFlow(ProUiState())
    val uiState: StateFlow<ProUiState> = _uiState.asStateFlow()

    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var userScopedJobs = mutableListOf<Job>()
    private var activeBookingJobs = mutableListOf<Job>()
    private var observedActiveBookingId: String? = null

    init {
        viewModelScope.launch {
            prefsStore.preferencesFlow.collectLatest { prefs ->
                _uiState.update { it.copy(dialCode = prefs.dialCode) }
            }
        }
        viewModelScope.launch {
            ProLocationTrackingService.telemetryState.collectLatest { tele ->
                _uiState.update { it.copy(telemetry = tele) }
            }
        }
        viewModelScope.launch {
            authManager.authStateFlow.collectLatest { user ->
                cancelUserScopedStreams()
                if (user == null) {
                    ProLocationTrackingService.stop(getApplication())
                    _uiState.update {
                        ProUiState(
                            authInitialized = true,
                            dialCode = it.dialCode,
                            telemetry = it.telemetry
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            authInitialized = true,
                            currentUser = user,
                            authError = null,
                            verificationId = null,
                            barberProfileLoaded = false
                        )
                    }
                    startUserScopedStreams(user)
                }
            }
        }
    }

    private fun startUserScopedStreams(user: FirebaseUser) {
        val uid = user.uid

        viewModelScope.launch {
            repository.ensureBarberUserDocument(user)
            try {
                val fcmToken = FirebaseMessaging.getInstance().token.await()
                repository.registerFcmToken(uid, fcmToken)
            } catch (e: Exception) {
                Log.w(TAG, "FCM token sync deferred: ${e.message}")
            }
        }

        userScopedJobs += viewModelScope.launch {
            repository.observeUserProfile(uid).collectLatest { profile ->
                _uiState.update { it.copy(userProfile = profile) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBarberProfile(uid).collectLatest { barber ->
                val previousStatus = _uiState.value.barberProfile?.approvalStatus
                _uiState.update { it.copy(barberProfile = barber, barberProfileLoaded = true) }
                if (barber?.approvalStatus == "APPROVED" && previousStatus != "APPROVED") {
                    try {
                        user.getIdToken(true).await()
                    } catch (e: Exception) {
                        Log.w(TAG, "ID token refresh after approval failed: ${e.message}")
                    }
                }
                syncForegroundTrackingWithState(barber, _uiState.value.activeBooking)
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBarberPayoutStatus(uid).collectLatest { payout ->
                _uiState.update { it.copy(payoutStatus = payout) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeServicesCatalog().collectLatest { list ->
                _uiState.update { it.copy(servicesCatalog = list) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observePlatformSettings().collectLatest { cfg ->
                _uiState.update { it.copy(settings = cfg) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeIncomingOffers(uid).collectLatest { offers ->
                _uiState.update { it.copy(incomingOffers = offers) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBarberBookings(uid).collectLatest { list ->
                _uiState.update { it.copy(bookings = list) }
                val active = list.firstOrNull { it.status in ProDomainLogic.ACTIVE_JOB_STATUSES }
                syncActiveBookingObservers(active)
                syncForegroundTrackingWithState(_uiState.value.barberProfile, active)
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBlockedSlots(uid).collectLatest { slots ->
                _uiState.update { it.copy(blockedSlots = slots) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBarberPayments(uid).collectLatest { payments ->
                val summary = ProDomainLogic.aggregateConfirmedEarnings(payments, System.currentTimeMillis())
                _uiState.update { it.copy(payments = payments, earningsSummary = summary) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeBarberReviews(uid).collectLatest { reviews ->
                _uiState.update { it.copy(reviews = reviews) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeNotifications(uid).collectLatest { notes ->
                _uiState.update { it.copy(notifications = notes) }
            }
        }
        userScopedJobs += viewModelScope.launch {
            repository.observeSupportTickets(uid).collectLatest { tickets ->
                _uiState.update { it.copy(supportTickets = tickets) }
            }
        }
    }

    private fun syncActiveBookingObservers(active: BookingRecord?) {
        if (active == null) {
            if (observedActiveBookingId != null) {
                activeBookingJobs.forEach { it.cancel() }
                activeBookingJobs.clear()
                observedActiveBookingId = null
                _uiState.update {
                    it.copy(
                        activeBookingIdInView = null,
                        activePrivateAddress = null,
                        customerLiveCoord = null
                    )
                }
            }
            return
        }

        if (observedActiveBookingId == active.id) return
        activeBookingJobs.forEach { it.cancel() }
        activeBookingJobs.clear()
        observedActiveBookingId = active.id

        activeBookingJobs += viewModelScope.launch {
            repository.observePrivateBookingAddress(active.id).collectLatest { addr ->
                _uiState.update { it.copy(activePrivateAddress = addr) }
            }
        }
        activeBookingJobs += viewModelScope.launch {
            rtdbRepo.observeCustomerLiveLocation(active.id).collectLatest { coord ->
                _uiState.update { it.copy(customerLiveCoord = coord) }
            }
        }
    }

    /**
     * Enforces compliant foreground GPS tracking:
     * - Active ONLY if APPROVED and (online && available && !paused) OR actively en route on an accepted booking.
     * - Automatically switches cadence: ~30s idle vs ~7s en-route.
     * - Never tracks when offline or unapproved.
     */
    private fun syncForegroundTrackingWithState(barber: BarberProfile?, activeBooking: BookingRecord?) {
        val app = getApplication<Application>()
        if (barber == null || barber.approvalStatus != "APPROVED") {
            if (_uiState.value.telemetry.isTracking) {
                ProLocationTrackingService.stop(app)
            }
            return
        }

        val isEnRoute = activeBooking != null && activeBooking.status in ProDomainLogic.EN_ROUTE_STATUSES
        val isAvailableIdle = barber.online && barber.available && !barber.availabilityPaused

        if (isEnRoute || isAvailableIdle) {
            ProLocationTrackingService.startOrUpdate(
                context = app,
                enRoute = isEnRoute,
                available = isAvailableIdle && !isEnRoute,
                maxRadiusKm = barber.maxRadiusKm,
                serviceModes = barber.serviceModes,
                serviceIds = barber.serviceIds,
                activeBookingId = if (isEnRoute) activeBooking?.id else null
            )
        } else if (_uiState.value.telemetry.isTracking) {
            ProLocationTrackingService.stop(app)
        }
    }

    private fun cancelUserScopedStreams() {
        userScopedJobs.forEach { it.cancel() }
        userScopedJobs.clear()
        activeBookingJobs.forEach { it.cancel() }
        activeBookingJobs.clear()
        observedActiveBookingId = null
    }

    // =========================================================================
    // AUTH ACTIONS
    // =========================================================================

    fun onDialCodeChange(code: String) {
        viewModelScope.launch { prefsStore.saveDialCode(code) }
    }

    fun sendSmsVerification(activity: Activity, e164Phone: String) {
        _uiState.update { it.copy(isSendingSms = true, authError = null) }
        authManager.sendSmsCode(activity, e164Phone, resendToken) { result ->
            when (result) {
                is ProSmsResult.CodeSent -> {
                    resendToken = result.resendToken
                    _uiState.update {
                        it.copy(isSendingSms = false, verificationId = result.verificationId, authError = null)
                    }
                }
                is ProSmsResult.AutoVerified -> {
                    _uiState.update { it.copy(isSendingSms = false, authError = null) }
                }
                is ProSmsResult.Error -> {
                    _uiState.update { it.copy(isSendingSms = false, authError = result.message) }
                }
            }
        }
    }

    fun verifySmsOtp(code: String) {
        val vid = _uiState.value.verificationId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingOtp = true, authError = null) }
            authManager.verifySmsOtp(vid, code)
                .onFailure { err ->
                    _uiState.update { it.copy(isVerifyingOtp = false, authError = err.message) }
                }
                .onSuccess {
                    _uiState.update { it.copy(isVerifyingOtp = false, authError = null) }
                }
        }
    }

    fun resetSmsFlow() {
        _uiState.update { it.copy(verificationId = null, authError = null) }
    }

    fun signOut() {
        viewModelScope.launch {
            val uid = _uiState.value.currentUser?.uid
            ProLocationTrackingService.stop(getApplication())
            if (uid != null) {
                rtdbRepo.removeBarberLocationAndSetOffline(uid)
                backendClient.updateBarberAvailability(online = false, available = false)
            }
            authManager.signOut()
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            val uid = _uiState.value.currentUser?.uid
            ProLocationTrackingService.stop(getApplication())
            if (uid != null) {
                rtdbRepo.removeBarberLocationAndSetOffline(uid)
            }
            backendClient.deleteUserAccount()
                .onSuccess {
                    authManager.signOut()
                }
                .onFailure { err ->
                    showMessage(err.message ?: "No se pudo eliminar la cuenta.")
                }
        }
    }

    // =========================================================================
    // REGISTRATION, PROFILE & PHOTO UPLOADS
    // =========================================================================

    fun buildRegistrationDraft(): BarberRegistrationDraft {
        val b = _uiState.value.barberProfile
        val u = _uiState.value.userProfile
        if (b == null) {
            return BarberRegistrationDraft(
                fullName = u?.displayName.orEmpty(),
                photoUrl = u?.photoUrl
            )
        }
        return BarberRegistrationDraft(
            fullName = b.displayName,
            businessName = b.businessName.orEmpty(),
            bio = b.bio.orEmpty(),
            city = b.city.orEmpty().ifBlank { "Madrid" },
            workZone = b.workZone.orEmpty(),
            yearsExperience = (b.yearsExperience ?: 2).toString(),
            maxRadiusKm = b.maxRadiusKm.toInt().coerceIn(1, 50),
            offersHome = "HOME" in b.serviceModes,
            offersShop = "SHOP" in b.serviceModes,
            selectedServiceIds = b.serviceIds.toSet(),
            customPricesEuros = b.customServicePrices.mapValues { "%.2f".format(it.value / 100.0) },
            customDurationsMin = b.customServiceDurations.mapValues { it.value.toString() },
            verificationNote = b.verificationNote.orEmpty(),
            photoUrl = b.photoUrl,
            portfolioUrls = b.portfolioUrls
        )
    }

    fun submitRegistration(draft: BarberRegistrationDraft) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingRegistration = true, authError = null) }
            repository.registerOrSubmitBarberProfile(user, draft, _uiState.value.servicesCatalog)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSubmittingRegistration = false,
                            editingRegistration = false,
                            subScreen = ProSubScreen.None
                        )
                    }
                    showMessage("Perfil profesional guardado correctamente.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSubmittingRegistration = false, authError = err.message) }
                    showMessage(err.message ?: "Error al guardar el perfil.")
                }
        }
    }

    fun uploadAvatar(uri: Uri, onUrlReady: (String) -> Unit) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true) }
            repository.uploadBarberAvatar(uid, uri)
                .onSuccess { url ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    onUrlReady(url)
                    showMessage("Fotografía subida correctamente.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    showMessage("No se pudo subir la imagen: ${err.message}")
                }
        }
    }

    fun uploadPortfolioPhoto(uri: Uri, onUrlReady: ((String) -> Unit)? = null) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true) }
            repository.uploadPortfolioPhoto(uid, uri)
                .onSuccess { url ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    if (onUrlReady != null) {
                        onUrlReady(url)
                    } else {
                        val current = _uiState.value.barberProfile?.portfolioUrls.orEmpty()
                        repository.updateBarberProfileFields(
                            uid,
                            mapOf("portfolioUrls" to (current + url).distinct().take(12))
                        )
                    }
                    showMessage("Foto añadida a tu galería.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    showMessage("Error al subir la foto: ${err.message}")
                }
        }
    }

    fun removePortfolioPhoto(url: String) {
        val uid = _uiState.value.currentUser?.uid ?: return
        val updated = _uiState.value.barberProfile?.portfolioUrls.orEmpty().filter { it != url }
        viewModelScope.launch {
            repository.updateBarberProfileFields(uid, mapOf("portfolioUrls" to updated))
                .onSuccess { showMessage("Foto eliminada de tu galería.") }
        }
    }

    fun uploadVerificationDocument(uri: Uri, onUploaded: () -> Unit) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true) }
            repository.uploadVerificationDocument(uid, uri)
                .onSuccess {
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    onUploaded()
                    showMessage("Documento de verificación guardado de forma segura.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    showMessage("Error al subir el documento: ${err.message}")
                }
        }
    }

    fun updateRadiusKm(radiusKm: Int) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            prefsStore.saveLastRadiusKm(radiusKm)
            repository.updateBarberProfileFields(uid, mapOf("maxRadiusKm" to radiusKm.toDouble()))
                .onSuccess { showMessage("Radio de desplazamiento actualizado a $radiusKm km.") }
                .onFailure { showMessage(it.message ?: "Error al actualizar el radio.") }
        }
    }

    fun saveServicesAndPricing(
        serviceIds: List<String>,
        customPrices: Map<String, Long>,
        customDurations: Map<String, Long>,
        modes: List<String>
    ) {
        val uid = _uiState.value.currentUser?.uid ?: return
        val minPrice = customPrices.values.minOrNull()?.toInt() ?: 2000
        viewModelScope.launch {
            repository.updateBarberProfileFields(
                uid,
                mapOf(
                    "serviceIds" to serviceIds,
                    "customServicePrices" to customPrices,
                    "customServiceDurations" to customDurations,
                    "serviceModes" to modes,
                    "startingPriceCents" to minPrice
                )
            ).onSuccess { showMessage("Servicios y tarifas guardados.") }
                .onFailure { showMessage(it.message ?: "No se pudieron guardar los servicios.") }
        }
    }

    fun saveWeeklySchedule(schedule: Map<String, String>) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            repository.updateBarberProfileFields(uid, mapOf("weeklySchedule" to schedule))
                .onSuccess { showMessage("Disponibilidad horaria actualizada.") }
                .onFailure { showMessage(it.message ?: "No se pudo guardar el horario.") }
        }
    }

    // =========================================================================
    // AVAILABILITY, GPS & BOOKING LIFECYCLE
    // =========================================================================

    fun refreshPreviewLocation() {
        viewModelScope.launch {
            val loc = ProLocationHelper.fetchCurrentLocation(getApplication())
            if (loc != null) {
                _uiState.update {
                    it.copy(previewLat = loc.latitude, previewLng = loc.longitude)
                }
            }
        }
    }

    fun toggleAvailability(enable: Boolean) {
        val barber = _uiState.value.barberProfile ?: return
        val uid = _uiState.value.currentUser?.uid ?: return

        if (enable && !ProDomainLogic.canReceiveRequests(barber.approvalStatus)) {
            showMessage("Tu cuenta debe estar en estado APPROVED para conectarte.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isTogglingAvailability = true) }
            val tele = _uiState.value.telemetry
            if (enable) {
                try {
                    _uiState.value.currentUser?.getIdToken(true)?.await()
                } catch (e: Exception) {
                    Log.w(TAG, "ID token refresh before availability failed: ${e.message}")
                }
                val freshLoc = if (tele.lat == null || tele.lng == null) {
                    ProLocationHelper.fetchCurrentLocation(getApplication())
                } else {
                    null
                }
                if (freshLoc != null) {
                    _uiState.update {
                        it.copy(previewLat = freshLoc.latitude, previewLng = freshLoc.longitude)
                    }
                }
                val resolvedLat = tele.lat ?: freshLoc?.latitude ?: _uiState.value.previewLat ?: barber.baseLat
                val resolvedLng = tele.lng ?: freshLoc?.longitude ?: _uiState.value.previewLng ?: barber.baseLng
                if (resolvedLat == null || resolvedLng == null) {
                    showMessage("No se pudo obtener tu señal GPS. Activa la ubicación del teléfono e inténtalo de nuevo.")
                    _uiState.update { it.copy(isTogglingAvailability = false) }
                    return@launch
                }
                // Ensure temporary pause is cleared when going available
                if (barber.availabilityPaused) {
                    repository.updateBarberProfileFields(uid, mapOf("availabilityPaused" to false))
                }
                backendClient.updateBarberAvailability(
                    online = true,
                    available = true,
                    lat = resolvedLat,
                    lng = resolvedLng,
                    maxRadiusKm = barber.maxRadiusKm,
                    accuracyMeters = tele.accuracyMeters.takeIf { it > 0f }
                        ?: freshLoc?.accuracy?.takeIf { it > 0f },
                    heading = tele.heading.takeIf { it > 0f }
                        ?: freshLoc?.bearing?.takeIf { it > 0f }
                ).onSuccess {
                    ProLocationTrackingService.startOrUpdate(
                        context = getApplication(),
                        enRoute = false,
                        available = true,
                        maxRadiusKm = barber.maxRadiusKm,
                        serviceModes = barber.serviceModes,
                        serviceIds = barber.serviceIds
                    )
                    showMessage("Estás disponible y visible en el mapa.")
                }.onFailure { err ->
                    showMessage(err.message ?: "No se pudo activar la disponibilidad.")
                }
            } else {
                ProLocationTrackingService.stop(getApplication())
                rtdbRepo.removeBarberLocationAndSetOffline(uid)
                backendClient.updateBarberAvailability(online = false, available = false)
                    .onSuccess { showMessage("Desconectado. Ubicación eliminada del mapa.") }
                    .onFailure { err -> showMessage(err.message ?: "Error al desconectar.") }
            }
            _uiState.update { it.copy(isTogglingAvailability = false) }
        }
    }

    fun togglePauseAvailability(paused: Boolean) {
        val uid = _uiState.value.currentUser?.uid ?: return
        val barber = _uiState.value.barberProfile ?: return
        viewModelScope.launch {
            repository.updateBarberProfileFields(uid, mapOf("availabilityPaused" to paused))
            backendClient.updateBarberAvailability(
                online = barber.online,
                available = barber.online && !paused
            )
            showMessage(
                if (paused) "Solicitudes pausadas temporalmente."
                else "Recepción de solicitudes reanudada."
            )
        }
    }

    fun acceptOffer(bookingId: String) {
        val uid = _uiState.value.currentUser?.uid ?: return
        val offer = _uiState.value.incomingOffers.firstOrNull { it.id == bookingId }
        if (offer != null && !ProDomainLogic.canAttemptOfferAccept(offer, uid, System.currentTimeMillis())) {
            showMessage("Esta oferta ya ha expirado o fue asignada a otro profesional.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isRespondingOffer = true) }
            backendClient.acceptBooking(bookingId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isRespondingOffer = false,
                            activeBookingIdInView = bookingId
                        )
                    }
                    showMessage("Reserva aceptada. Dirección exacta del cliente desbloqueada.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isRespondingOffer = false) }
                    showMessage(err.message ?: "No se pudo aceptar la reserva.")
                }
        }
    }

    fun rejectOffer(bookingId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRespondingOffer = true) }
            backendClient.rejectBooking(bookingId, "Rechazada por el barbero")
                .onSuccess { showMessage("Solicitud rechazada.") }
                .onFailure { showMessage(it.message ?: "Error al rechazar la solicitud.") }
            _uiState.update { it.copy(isRespondingOffer = false) }
        }
    }

    fun expireOffer(bookingId: String) {
        viewModelScope.launch {
            backendClient.expireBookingOffer(bookingId)
        }
    }

    fun markEnRoute(bookingId: String) = runJobAction {
        backendClient.markBarberEnRoute(bookingId)
            .onSuccess { showMessage("Estado actualizado: En camino. GPS acelerado a 5-10 s.") }
            .onFailure { showMessage(it.message ?: "Error al actualizar estado.") }
    }

    fun markArrived(bookingId: String) = runJobAction {
        backendClient.markBarberArrived(bookingId)
            .onSuccess { showMessage("Cliente notificado: Has llegado.") }
            .onFailure { showMessage(it.message ?: "Error al marcar llegada.") }
    }

    fun startService(bookingId: String) = runJobAction {
        backendClient.startService(bookingId)
            .onSuccess { showMessage("Servicio iniciado.") }
            .onFailure { showMessage(it.message ?: "Error al iniciar servicio.") }
    }

    fun completeBooking(bookingId: String, cashCollected: Boolean) = runJobAction {
        backendClient.completeBooking(bookingId, cashCollected)
            .onSuccess {
                _uiState.update { it.copy(activeBookingIdInView = null) }
                showMessage("Servicio finalizado y registrado en tus ingresos.")
            }
            .onFailure { showMessage(it.message ?: "Error al finalizar servicio.") }
    }

    fun cancelBooking(bookingId: String, reason: String) = runJobAction {
        backendClient.cancelBooking(bookingId, reason)
            .onSuccess {
                _uiState.update { it.copy(activeBookingIdInView = null) }
                showMessage("Reserva cancelada.")
            }
            .onFailure { showMessage(it.message ?: "Error al cancelar reserva.") }
    }

    private fun runJobAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingJob = true) }
            block()
            _uiState.update { it.copy(isUpdatingJob = false) }
        }
    }

    // =========================================================================
    // AGENDA, STRIPE CONNECT, NOTIFICATIONS & SUPPORT
    // =========================================================================

    fun addBlockedSlot(startMs: Long, endMs: Long, reason: String) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            repository.addBlockedSlot(uid, startMs, endMs, reason)
                .onSuccess { showMessage("Franja bloqueada en tu agenda.") }
                .onFailure { showMessage(it.message ?: "No se pudo bloquear la franja.") }
        }
    }

    fun deleteBlockedSlot(slotId: String) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            repository.deleteBlockedSlot(uid, slotId)
                .onSuccess { showMessage("Bloqueo eliminado.") }
        }
    }

    fun startStripeConnectOnboarding(onUrlReady: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningStripe = true) }
            backendClient.createStripeConnectAccount()
                .onSuccess { res ->
                    _uiState.update { it.copy(isOpeningStripe = false) }
                    onUrlReady(res.onboardingUrl)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isOpeningStripe = false) }
                    showMessage(err.message ?: "No se pudo iniciar el alta en Stripe Connect.")
                }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun createSupportTicket(category: String, subject: String, description: String) {
        val uid = _uiState.value.currentUser?.uid ?: return
        viewModelScope.launch {
            repository.createSupportTicket(uid, category, subject, description)
                .onSuccess { showMessage("Ticket enviado al equipo de soporte.") }
                .onFailure { showMessage(it.message ?: "Error al enviar el ticket.") }
        }
    }

    // =========================================================================
    // NAVIGATION & UI HELPERS
    // =========================================================================

    fun selectTab(tab: ProTab) {
        _uiState.update { it.copy(selectedTab = tab, subScreen = ProSubScreen.None) }
    }

    fun openSubScreen(screen: ProSubScreen) {
        if (screen == ProSubScreen.ProfileEdit) {
            _uiState.update { it.copy(editingRegistration = true, subScreen = ProSubScreen.None) }
        } else {
            _uiState.update { it.copy(subScreen = screen) }
        }
    }

    fun closeSubScreen() {
        _uiState.update { it.copy(subScreen = ProSubScreen.None, editingRegistration = false) }
    }

    fun openActiveJob(bookingId: String?) {
        _uiState.update { it.copy(activeBookingIdInView = bookingId) }
    }

    fun closeActiveJobView() {
        _uiState.update { it.copy(activeBookingIdInView = null) }
    }

    fun handleIncomingDeepLink(bookingId: String?, type: String?) {
        if (!bookingId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    selectedTab = ProTab.RADAR,
                    activeBookingIdInView = if (type != "BOOKING_OFFER") bookingId else it.activeBookingIdInView
                )
            }
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        private const val TAG = "ProAppViewModel"
    }
}
