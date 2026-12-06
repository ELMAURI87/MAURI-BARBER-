package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.firebase.MauriBarberBackendClient
import com.example.core.firebase.MauriBarberRepository
import com.example.core.firebase.RealtimeLocationRepository
import com.example.core.model.BarberFilterState
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingPrivateAddress
import com.example.core.model.BookingStatus
import com.example.core.model.CreateBookingResult
import com.example.core.model.EnrichedBarberCard
import com.example.core.model.FavoriteBarber
import com.example.core.model.LiveBarberLocation
import com.example.core.model.NearbyBarberMatch
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentRecord
import com.example.core.model.PlatformSettings
import com.example.core.model.Review
import com.example.core.model.SavedAddress
import com.example.core.model.ServiceMode
import com.example.core.model.Shop
import com.example.core.model.SupportTicket
import com.example.core.model.UserNotification
import com.example.core.model.UserProfile
import com.example.core.prefs.ClientPreferencesStore
import com.example.core.prefs.PersistedClientPrefs
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data object Missing : ProfileLoadState
    data class Loaded(val profile: UserProfile) : ProfileLoadState
    data class Error(val message: String) : ProfileLoadState
}

data class ClientLocalState(
    val filter: BarberFilterState = BarberFilterState(),
    val selectedServiceIds: Set<String> = emptySet(),
    val preselectedBarberId: String? = null,
    val preselectedShopId: String? = null,
    val routeMatches: Map<String, NearbyBarberMatch> = emptyMap(),
    val pinLat: Double? = null,
    val pinLng: Double? = null,
    val pinAreaLabel: String = "",
    val busyAction: String? = null,
    val searchingNearby: Boolean = false,
    val nearbySearchError: String? = null,
    val streamError: String? = null,
    val snackbarMessage: String? = null
)

data class ClientAppUiState(
    val userId: String = "",
    val profileState: ProfileLoadState = ProfileLoadState.Loading,
    val prefs: PersistedClientPrefs = PersistedClientPrefs(),
    val services: List<BarberService> = emptyList(),
    val approvedBarbers: List<BarberProfile> = emptyList(),
    val liveLocations: Map<String, LiveBarberLocation> = emptyMap(),
    val shops: List<Shop> = emptyList(),
    val bookings: List<Booking> = emptyList(),
    val customerReviews: List<Review> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val favorites: List<FavoriteBarber> = emptyList(),
    val savedAddresses: List<SavedAddress> = emptyList(),
    val notifications: List<UserNotification> = emptyList(),
    val supportTickets: List<SupportTicket> = emptyList(),
    val settings: PlatformSettings = PlatformSettings(),
    val local: ClientLocalState = ClientLocalState()
) {
    val favoriteBarberIds: Set<String>
        get() = favorites.map { it.barberId.ifBlank { it.id } }.toSet()

    val reviewedBookingIds: Set<String>
        get() = customerReviews.map { it.bookingId.ifBlank { it.id } }.toSet()

    val unreadNotificationsCount: Int
        get() = notifications.count { !it.read }

    val activeBookings: List<Booking>
        get() = bookings.filter { BookingStatus.fromRaw(it.status).isActive() }

    val historyBookings: List<Booking>
        get() = bookings.filter { BookingStatus.fromRaw(it.status).isTerminal() }

    val primaryActiveBooking: Booking?
        get() = activeBookings.firstOrNull()

    val effectiveLat: Double?
        get() = local.pinLat ?: prefs.lastLat ?: savedAddresses.firstOrNull { it.primary }?.latitude

    val effectiveLng: Double?
        get() = local.pinLng ?: prefs.lastLng ?: savedAddresses.firstOrNull { it.primary }?.longitude

    val filteredBarbers: List<EnrichedBarberCard>
        get() = MauriBarberDomainLogic.filterAndEnrichBarbers(
            barbers = approvedBarbers,
            liveLocations = liveLocations,
            routeMatches = local.routeMatches,
            services = services,
            favoriteBarberIds = favoriteBarberIds,
            customerLat = effectiveLat,
            customerLng = effectiveLng,
            filter = local.filter,
            nowMs = System.currentTimeMillis(),
            staleMaxAgeSeconds = settings.staleLocationMaxAgeSeconds
        )

    val filteredShops: List<Shop>
        get() {
            val q = local.filter.searchQuery.trim().lowercase()
            val lat = effectiveLat
            val lng = effectiveLng
            return shops.filter { shop ->
                if (!shop.active) return@filter false
                val queryMatch = q.isEmpty() ||
                    shop.name.lowercase().contains(q) ||
                    shop.address.lowercase().contains(q) ||
                    shop.city.lowercase().contains(q)
                if (!queryMatch) return@filter false
                if (lat != null && lng != null) {
                    val dist = MauriBarberDomainLogic.computeHaversineKm(lat, lng, shop.latitude, shop.longitude)
                    dist <= local.filter.maxDistanceKm
                } else {
                    true
                }
            }.sortedBy { shop ->
                if (lat != null && lng != null) {
                    MauriBarberDomainLogic.computeHaversineKm(lat, lng, shop.latitude, shop.longitude)
                } else {
                    0.0
                }
            }
        }
}

private data class CoreCatalogBundle(
    val profileState: ProfileLoadState,
    val prefs: PersistedClientPrefs,
    val services: List<BarberService>,
    val barbers: List<BarberProfile>,
    val shops: List<Shop>,
    val settings: PlatformSettings,
    val liveLocations: Map<String, LiveBarberLocation>
)

private data class CustomerRecordsBundle(
    val bookings: List<Booking>,
    val reviews: List<Review>,
    val payments: List<PaymentRecord>,
    val favorites: List<FavoriteBarber>,
    val savedAddresses: List<SavedAddress>,
    val notifications: List<UserNotification>,
    val supportTickets: List<SupportTicket>
)

class ClientAppViewModel(
    private val repository: MauriBarberRepository,
    private val backendClient: MauriBarberBackendClient,
    private val realtimeLocationRepo: RealtimeLocationRepository,
    private val prefsStore: ClientPreferencesStore,
    val currentUserId: String
) : ViewModel() {

    private val localState = MutableStateFlow(ClientLocalState())
    private var releasePresence: (() -> Unit)? = null

    private fun <T> Flow<T>.safeFirestoreStream(
        fallback: T,
        sourceLabel: String
    ): Flow<T> = catch { error ->
        val firestoreEx = unwrapFirestoreException(error)
        if (firestoreEx == null && error is CancellationException) throw error
        val message = firestoreEx?.localizedMessage
            ?: error.localizedMessage
            ?: "No se pudo sincronizar $sourceLabel."
        localState.update { state ->
            if (state.streamError == null) state.copy(streamError = message) else state
        }
        emit(fallback)
    }

    private val profileFlow: Flow<ProfileLoadState> = repository.observeCurrentUser(currentUserId)
        .map { profile ->
            if (profile == null) ProfileLoadState.Missing else ProfileLoadState.Loaded(profile)
        }
        .catch { error ->
            val firestoreEx = unwrapFirestoreException(error)
            if (firestoreEx == null && error is CancellationException) throw error
            emit(
                ProfileLoadState.Error(
                    firestoreEx?.localizedMessage
                        ?: error.localizedMessage
                        ?: "Error cargando tu perfil."
                )
            )
        }

    private val coreCatalogFlow: Flow<CoreCatalogBundle> = combine(
        profileFlow,
        prefsStore.preferencesFlow.catch { emit(PersistedClientPrefs()) },
        repository.observeActiveServices().safeFirestoreStream(emptyList(), "servicios"),
        repository.observeApprovedBarbers().safeFirestoreStream(emptyList(), "barberos"),
        repository.observeActiveShops().safeFirestoreStream(emptyList(), "barberías")
    ) { profile, prefs, services, barbers, shops ->
        CoreCatalogBundle(
            profileState = profile,
            prefs = prefs,
            services = services,
            barbers = barbers,
            shops = shops,
            settings = PlatformSettings(),
            liveLocations = emptyMap()
        )
    }.combine(
        repository.observeGlobalSettings().safeFirestoreStream(PlatformSettings(), "configuración")
    ) { bundle, settings ->
        bundle.copy(settings = settings)
    }.combine(
        realtimeLocationRepo.observeAvailableBarberLocations().catch { emit(emptyMap()) }
    ) { bundle, locations ->
        bundle.copy(liveLocations = locations)
    }

    private val customerRecordsFlow: Flow<CustomerRecordsBundle> = combine(
        repository.observeCustomerBookings(currentUserId).safeFirestoreStream(emptyList(), "reservas"),
        repository.observeCustomerReviews(currentUserId).safeFirestoreStream(emptyList(), "reseñas"),
        repository.observeBookingPayments(currentUserId).safeFirestoreStream(emptyList(), "pagos"),
        repository.observeFavorites(currentUserId).safeFirestoreStream(emptyList(), "favoritos"),
        repository.observeSavedAddresses(currentUserId).safeFirestoreStream(emptyList(), "direcciones")
    ) { bookings, reviews, payments, favorites, addresses ->
        CustomerRecordsBundle(
            bookings = bookings,
            reviews = reviews,
            payments = payments,
            favorites = favorites,
            savedAddresses = addresses,
            notifications = emptyList(),
            supportTickets = emptyList()
        )
    }.combine(
        repository.observeUserNotifications(currentUserId).safeFirestoreStream(emptyList(), "notificaciones")
    ) { bundle, notifications ->
        bundle.copy(notifications = notifications)
    }.combine(
        repository.observeSupportTickets(currentUserId).safeFirestoreStream(emptyList(), "soporte")
    ) { bundle, tickets ->
        bundle.copy(supportTickets = tickets)
    }

    val uiState: StateFlow<ClientAppUiState> = combine(
        coreCatalogFlow,
        customerRecordsFlow,
        localState.asStateFlow()
    ) { catalog, records, local ->
        ClientAppUiState(
            userId = currentUserId,
            profileState = catalog.profileState,
            prefs = catalog.prefs,
            services = catalog.services,
            approvedBarbers = catalog.barbers,
            liveLocations = catalog.liveLocations,
            shops = catalog.shops,
            bookings = records.bookings,
            customerReviews = records.reviews,
            payments = records.payments,
            favorites = records.favorites,
            savedAddresses = records.savedAddresses,
            notifications = records.notifications,
            supportTickets = records.supportTickets,
            settings = catalog.settings,
            local = local
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ClientAppUiState(userId = currentUserId)
    )

    init {
        releasePresence = realtimeLocationRepo.bindCustomerPresence(currentUserId)
        viewModelScope.launch {
            prefsStore.preferencesFlow.catch { }.collect { prefs ->
                localState.update { current ->
                    if (current.pinLat == null && prefs.lastLat != null && prefs.lastLng != null) {
                        current.copy(
                            filter = current.filter.copy(serviceMode = prefs.lastServiceMode),
                            pinLat = prefs.lastLat,
                            pinLng = prefs.lastLng,
                            pinAreaLabel = prefs.lastAddressLabel
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    override fun onCleared() {
        releasePresence?.invoke()
        releasePresence = null
        super.onCleared()
    }

    // --- Detail stream helpers ---

    fun observeBarberById(barberId: String): Flow<BarberProfile?> =
        repository.observeBarberById(barberId).safeFirestoreStream(null, "barbero")

    fun observeBarberReviews(barberId: String): Flow<List<Review>> =
        repository.observeBarberReviews(barberId).safeFirestoreStream(emptyList(), "valoraciones")

    fun observeBookingById(bookingId: String): Flow<Booking?> =
        repository.observeBookingById(bookingId).safeFirestoreStream(null, "reserva")

    fun observeBookingPrivateAddress(bookingId: String): Flow<BookingPrivateAddress?> =
        repository.observeBookingPrivateAddress(bookingId).safeFirestoreStream(null, "dirección")

    fun observeSingleBarberLocation(barberId: String): Flow<LiveBarberLocation?> =
        realtimeLocationRepo.observeSingleBarberLocation(barberId).catch { emit(null) }

    // --- Feedback ---

    fun clearSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }

    fun clearStreamError() {
        localState.update { it.copy(streamError = null) }
    }

    fun showMessage(message: String) {
        localState.update { it.copy(snackbarMessage = message) }
    }

    // --- Onboarding & Profile ---

    fun syncFcmToken() {
        viewModelScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (!token.isNullOrBlank()) {
                    repository.registerFcmToken(token)
                }
            } catch (_: Exception) {
                // Ignored cleanly when Play Services/FCM token is not yet available
            }
        }
    }

    fun signOut(onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                repository.unregisterFcmToken(token)
            } catch (_: Exception) {
                // Logout must still proceed if FCM is unavailable.
            }
            onComplete()
        }
    }

    fun createProfile(
        displayName: String,
        phoneNumberE164: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "create_profile") }
            val result = repository.createCustomerProfile(displayName, phoneNumberE164)
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                syncFcmToken()
                onSuccess()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo guardar tu perfil.")
            }
        }
    }

    fun updateProfile(
        displayName: String,
        phoneNumberE164: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "update_profile") }
            val result = repository.updateCustomerProfile(displayName, phoneNumberE164)
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                showMessage("Perfil actualizado.")
                onSuccess()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo actualizar tu perfil.")
            }
        }
    }

    fun markPermissionsCompleted() {
        viewModelScope.launch {
            prefsStore.markPermissionsPromptCompleted()
        }
    }

    // --- Discovery, Filters & Location ---

    fun setServiceMode(mode: ServiceMode) {
        localState.update { it.copy(filter = it.filter.copy(serviceMode = mode)) }
        viewModelScope.launch { prefsStore.setLastServiceMode(mode) }
    }

    fun updateFilter(transform: (BarberFilterState) -> BarberFilterState) {
        localState.update { it.copy(filter = transform(it.filter)) }
    }

    fun resetFilters() {
        val currentMode = localState.value.filter.serviceMode
        localState.update { it.copy(filter = BarberFilterState(serviceMode = currentMode)) }
    }

    fun setPinLocation(lat: Double, lng: Double, areaLabel: String = "") {
        localState.update {
            it.copy(
                pinLat = lat,
                pinLng = lng,
                pinAreaLabel = areaLabel.ifBlank { it.pinAreaLabel }
            )
        }
        viewModelScope.launch {
            prefsStore.saveLastSelectedLocation(areaLabel, lat, lng)
        }
    }

    fun searchNearbyBarbersFromServer(
        lat: Double,
        lng: Double,
        serviceIds: List<String>,
        mode: ServiceMode,
        scheduledAtIso: String? = null,
        shopId: String? = null
    ) {
        viewModelScope.launch {
            localState.update {
                it.copy(searchingNearby = true, nearbySearchError = null, routeMatches = emptyMap())
            }
            val result = backendClient.findNearbyBarbers(
                lat = lat,
                lng = lng,
                serviceIds = serviceIds,
                serviceMode = mode,
                scheduledAtIso = scheduledAtIso,
                shopId = shopId
            )
            localState.update { it.copy(searchingNearby = false) }
            result.onSuccess { matches ->
                localState.update {
                    it.copy(
                        routeMatches = matches.associateBy { m -> m.barberId },
                        nearbySearchError = null
                    )
                }
                if (matches.isEmpty()) {
                    showMessage("No hay barberos disponibles en tu radio ahora mismo.")
                } else {
                    showMessage("${matches.size} profesional(es) encontrado(s) con distancia calculada.")
                }
            }.onFailure { err ->
                val message = if (err.message.orEmpty().contains("Servicio no disponible", ignoreCase = true)) {
                    "El catálogo de servicios no está disponible. Contacta con administración."
                } else {
                    err.localizedMessage ?: "No se pudo consultar la búsqueda en servidor."
                }
                localState.update { it.copy(routeMatches = emptyMap(), nearbySearchError = message) }
                showMessage(message)
            }
        }
    }

    // --- Services Selection & Preselection ---

    fun toggleServiceSelection(serviceId: String) {
        localState.update { state ->
            val next = if (serviceId in state.selectedServiceIds) {
                state.selectedServiceIds - serviceId
            } else {
                state.selectedServiceIds + serviceId
            }
            state.copy(selectedServiceIds = next)
        }
    }

    fun prepareBooking(
        mode: ServiceMode? = null,
        barberId: String? = null,
        shopId: String? = null,
        serviceIds: Set<String>? = null
    ) {
        localState.update { state ->
            state.copy(
                filter = if (mode != null) state.filter.copy(serviceMode = mode) else state.filter,
                preselectedBarberId = barberId,
                preselectedShopId = shopId,
                selectedServiceIds = serviceIds ?: state.selectedServiceIds
            )
        }
    }

    // --- Bookings & Payments ---

    fun createBooking(
        serviceIds: List<String>,
        serviceMode: ServiceMode,
        shopId: String?,
        preferredBarberId: String?,
        paymentMethod: PaymentMethod,
        scheduledAtIso: String,
        publicAreaLabel: String,
        exactAddress: String,
        floorDoor: String?,
        postalCode: String,
        city: String,
        exactLat: Double,
        exactLng: Double,
        accessNotes: String?,
        idempotencyKey: String,
        onCreated: (CreateBookingResult) -> Unit
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "create_booking") }
            val result = backendClient.createBooking(
                serviceIds = serviceIds,
                serviceMode = serviceMode,
                shopId = shopId,
                preferredBarberId = preferredBarberId,
                paymentMethod = paymentMethod,
                scheduledAtIso = scheduledAtIso,
                publicAreaLabel = publicAreaLabel,
                exactAddress = exactAddress,
                floorDoor = floorDoor,
                postalCode = postalCode,
                city = city,
                exactLat = exactLat,
                exactLng = exactLng,
                accessNotes = accessNotes,
                idempotencyKey = idempotencyKey
            )
            localState.update { it.copy(busyAction = null) }
            result.onSuccess { created ->
                localState.update {
                    it.copy(
                        selectedServiceIds = emptySet(),
                        preselectedBarberId = null,
                        preselectedShopId = null
                    )
                }
                if (serviceMode == ServiceMode.HOME) {
                    realtimeLocationRepo.publishCustomerBookingLocation(
                        bookingId = created.bookingId,
                        lat = exactLat,
                        lng = exactLng
                    )
                }
                onCreated(created)
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo crear la reserva.")
            }
        }
    }

    fun cancelBooking(bookingId: String, reason: String, onCancelled: () -> Unit = {}) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "cancel_$bookingId") }
            val result = backendClient.cancelBooking(bookingId, reason)
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                realtimeLocationRepo.clearCustomerBookingLocation(bookingId)
                showMessage("Reserva cancelada.")
                onCancelled()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo cancelar la reserva.")
            }
        }
    }

    fun expireBookingOffer(bookingId: String) {
        viewModelScope.launch {
            backendClient.expireBookingOffer(bookingId).onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo reasignar la oferta.")
            }
        }
    }

    // --- Reviews, Favorites, Addresses, Notifications, Support, Account ---

    fun submitReview(
        bookingId: String,
        barberId: String,
        rating: Int,
        comment: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "review_$bookingId") }
            val result = repository.submitVerifiedReview(bookingId, barberId, rating, comment)
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                showMessage("¡Gracias por tu valoración verificada!")
                onSuccess()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo enviar la valoración.")
            }
        }
    }

    fun toggleFavorite(barber: BarberProfile, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(barber, currentlyFavorite).onSuccess { nowFav ->
                showMessage(if (nowFav) "Añadido a favoritos." else "Eliminado de favoritos.")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo actualizar favoritos.")
            }
        }
    }

    fun removeFavoriteById(barberId: String, displayName: String) {
        toggleFavorite(BarberProfile(id = barberId, displayName = displayName), currentlyFavorite = true)
    }

    fun saveAddress(
        addressId: String?,
        label: String,
        exactAddress: String,
        floorDoor: String?,
        postalCode: String,
        city: String,
        latitude: Double,
        longitude: Double,
        accessNotes: String?,
        primary: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "save_address") }
            val result = repository.saveAddress(
                addressId = addressId,
                label = label,
                exactAddress = exactAddress,
                floorDoor = floorDoor,
                postalCode = postalCode,
                city = city,
                latitude = latitude,
                longitude = longitude,
                accessNotes = accessNotes,
                primary = primary
            )
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                showMessage("Dirección guardada.")
                onSaved()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo guardar la dirección.")
            }
        }
    }

    fun deleteAddress(addressId: String) {
        viewModelScope.launch {
            repository.deleteSavedAddress(addressId).onSuccess {
                showMessage("Dirección eliminada.")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo eliminar la dirección.")
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch { repository.markNotificationRead(notificationId) }
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch { repository.deleteNotification(notificationId) }
    }

    fun createSupportTicket(
        category: String,
        subject: String,
        description: String,
        bookingId: String? = null,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "support_ticket") }
            val result = repository.createSupportTicket(
                category = category,
                subject = subject,
                description = description,
                bookingId = bookingId
            )
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                showMessage("Incidencia registrada. Te responderemos pronto.")
                onCreated()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo enviar la incidencia.")
            }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            localState.update { it.copy(busyAction = "delete_account") }
            val result = backendClient.deleteUserAccount()
            localState.update { it.copy(busyAction = null) }
            result.onSuccess {
                onDeleted()
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "No se pudo eliminar la cuenta.")
            }
        }
    }

    private companion object {
        fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
            generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
    }
}
