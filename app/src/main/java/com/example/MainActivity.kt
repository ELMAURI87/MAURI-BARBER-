package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.firebase.MauriBarberBackendClient
import com.example.core.firebase.MauriBarberMessagingService
import com.example.core.update.ClientUpdatePrompt
import com.example.core.firebase.MauriBarberRepository
import com.example.core.firebase.RealtimeLocationRepository
import com.example.core.firebase.authStateFlow
import com.example.core.firebase.signOut
import com.example.core.model.BarberApprovalStatus
import com.example.core.model.ServiceMode
import com.example.core.prefs.ClientPreferencesStore
import com.example.core.prefs.PersistedClientPrefs
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.MauriBrandBadge
import com.example.ui.screens.auth.PermissionsOnboardingScreen
import com.example.ui.screens.auth.PhoneAuthScreen
import com.example.ui.screens.auth.ProfileOnboardingScreen
import com.example.ui.screens.booking.BookingFlowScreen
import com.example.ui.screens.bookings.BookingsHistoryScreen
import com.example.ui.screens.explore.BarberProfileScreen
import com.example.ui.screens.explore.HomeMapScreen
import com.example.ui.screens.explore.ShopDetailScreen
import com.example.ui.screens.profile.FavoritesScreen
import com.example.ui.screens.profile.LegalScreen
import com.example.ui.screens.profile.NotificationsScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.profile.SavedAddressesScreen
import com.example.ui.screens.profile.SupportScreen
import com.example.ui.screens.services.ServicesCatalogScreen
import com.example.ui.screens.tracking.LiveTrackingScreen
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.MauriBarberTheme
import com.example.ui.viewmodel.ClientAppViewModel
import com.example.ui.viewmodel.ProfileLoadState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

object MauriRoutes {
    const val ROUTE_EXPLORE = "explore"
    const val ROUTE_SERVICES = "services"
    const val ROUTE_BOOKINGS = "bookings"
    const val ROUTE_PROFILE = "profile"
    const val ROUTE_BOOKING_FLOW = "booking_flow"
    const val ROUTE_BARBER_DETAIL = "barber_detail/{barberId}"
    const val ROUTE_SHOP_DETAIL = "shop_detail/{shopId}"
    const val ROUTE_LIVE_TRACKING = "live_tracking/{bookingId}"
    const val ROUTE_FAVORITES = "favorites"
    const val ROUTE_ADDRESSES = "saved_addresses"
    const val ROUTE_NOTIFICATIONS = "notifications"
    const val ROUTE_SUPPORT = "support"
    const val ROUTE_LEGAL = "legal"

    fun barberDetail(barberId: String) = "barber_detail/$barberId"
    fun shopDetail(shopId: String) = "shop_detail/$shopId"
    fun liveTracking(bookingId: String) = "live_tracking/$bookingId"
}

private enum class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    EXPLORE(MauriRoutes.ROUTE_EXPLORE, R.string.nav_explore, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_explore"),
    SERVICES(MauriRoutes.ROUTE_SERVICES, R.string.nav_services, Icons.Filled.ContentCut, Icons.Outlined.ContentCut, "nav_services"),
    BOOKINGS(MauriRoutes.ROUTE_BOOKINGS, R.string.nav_bookings, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_bookings"),
    PROFILE(MauriRoutes.ROUTE_PROFILE, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {

    private val deepLinkBookingId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        deepLinkBookingId.value = intent?.getStringExtra(MauriBarberMessagingService.EXTRA_BOOKING_ID)

        setContent {
            MauriBarberTheme {
                Box {
                    if (FirebaseRuntime.isConfigured) {
                        MauriBarberRootApp(
                            pendingBookingDeepLink = deepLinkBookingId.value,
                            onConsumeDeepLink = { deepLinkBookingId.value = null }
                        )
                    } else {
                        FirebaseConfigurationRequiredScreen()
                    }
                    ClientUpdatePrompt()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val bookingId = intent.getStringExtra(MauriBarberMessagingService.EXTRA_BOOKING_ID)
        if (!bookingId.isNullOrBlank()) {
            deepLinkBookingId.value = bookingId
        }
    }
}

@Composable
private fun FirebaseConfigurationRequiredScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianVoid).padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MauriBrandBadge()
            Text("Configuración pendiente", color = ChampagneGold, style = MaterialTheme.typography.headlineSmall)
            Text(
                "Esta APK no contiene la configuración Android de Firebase del proyecto MAURI BARBER. " +
                    "Descarga una build generada por CI después de añadir el google-services.json correspondiente; " +
                    "no se han cargado datos ficticios.",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun MauriBarberRootApp(
    pendingBookingDeepLink: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsStore = remember(context) { ClientPreferencesStore(context) }
    val persistedPrefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = PersistedClientPrefs())

    val authUser by remember { Firebase.auth.authStateFlow() }
        .collectAsState(initial = Firebase.auth.currentUser)

    val user = authUser
    if (user == null) {
        PhoneAuthScreen(
            initialDialCode = persistedPrefs.lastDialCode,
            onDialCodeSaved = { dial ->
                scope.launch { prefsStore.setLastDialCode(dial) }
            }
        )
    } else {
        // Strict key(user.uid) scoping so all Firestore snapshot listeners reset cleanly on account switch
        key(user.uid) {
            val viewModel: ClientAppViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        ClientAppViewModel(
                            repository = MauriBarberRepository(context),
                            backendClient = MauriBarberBackendClient(),
                            realtimeLocationRepo = RealtimeLocationRepository(),
                            prefsStore = prefsStore,
                            currentUserId = user.uid
                        )
                    }
                }
            )
            AuthenticatedClientShell(
                viewModel = viewModel,
                authDisplayName = user.displayName.orEmpty(),
                authVerifiedPhone = user.phoneNumber,
                pendingBookingDeepLink = pendingBookingDeepLink,
                onConsumeDeepLink = onConsumeDeepLink,
                onSignOut = {
                    viewModel.signOut { signOut(scope = scope) }
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedClientShell(
    viewModel: ClientAppViewModel,
    authDisplayName: String,
    authVerifiedPhone: String?,
    pendingBookingDeepLink: String?,
    onConsumeDeepLink: () -> Unit,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.local.snackbarMessage) {
        val msg = uiState.local.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(uiState.local.streamError) {
        val err = uiState.local.streamError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar("Sincronización: $err")
        viewModel.clearStreamError()
    }

    when (val profileState = uiState.profileState) {
        ProfileLoadState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianVoid),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MauriBrandBadge()
                    CircularProgressIndicator(
                        color = BurnishedGold,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        is ProfileLoadState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianVoid).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EditorialEmptyStateCard(
                    title = "No se pudo cargar tu perfil",
                    body = profileState.message,
                    actionLabel = stringResource(R.string.action_sign_out),
                    onAction = onSignOut
                )
            }
        }

        ProfileLoadState.Missing -> {
            Scaffold(
                containerColor = ObsidianVoid,
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { _ ->
                ProfileOnboardingScreen(
                    initialDisplayName = authDisplayName,
                    verifiedPhoneNumber = authVerifiedPhone,
                    isSaving = uiState.local.busyAction == "create_profile",
                    onSave = { name, phone -> viewModel.createProfile(name, phone) },
                    onSignOut = onSignOut
                )
            }
        }

        is ProfileLoadState.Loaded -> {
            LaunchedEffect(profileState.profile.id) {
                viewModel.syncFcmToken()
            }

            if (!uiState.prefs.permissionsPromptCompleted) {
                PermissionsOnboardingScreen(
                    onContinue = { viewModel.markPermissionsCompleted() }
                )
                return
            }

            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            val topLevelRoutes = remember { TopLevelTab.entries.map { it.route }.toSet() }
            val showTopLevelNav = currentRoute in topLevelRoutes

            LaunchedEffect(pendingBookingDeepLink) {
                val targetId = pendingBookingDeepLink?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
                onConsumeDeepLink()
                navController.navigate(MauriRoutes.liveTracking(targetId))
            }

            val navigateToTab: (TopLevelTab) -> Unit = { tab ->
                navController.navigate(tab.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = ObsidianVoid,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showTopLevelNav && !useRail) {
                            NavigationBar(
                                containerColor = CharcoalDeep,
                                tonalElevation = 0.dp
                            ) {
                                TopLevelTab.entries.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    val badge = when (tab) {
                                        TopLevelTab.BOOKINGS -> uiState.activeBookings.size
                                        TopLevelTab.PROFILE -> uiState.unreadNotificationsCount
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (badge > 0) {
                                                        Badge(containerColor = BurnishedGold, contentColor = ObsidianVoid) {
                                                            Text("$badge")
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = ChampagneGold,
                                            selectedTextColor = ChampagneGold,
                                            indicatorColor = AntiqueGoldContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                        if (showTopLevelNav && useRail) {
                            NavigationRail(
                                containerColor = CharcoalDeep,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.height(12.dp))
                                TopLevelTab.entries.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = ChampagneGold,
                                            selectedTextColor = ChampagneGold,
                                            indicatorColor = AntiqueGoldContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = MauriRoutes.ROUTE_EXPLORE,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            composable(MauriRoutes.ROUTE_EXPLORE) {
                                HomeMapScreen(
                                    uiState = uiState,
                                    onModeChange = { viewModel.setServiceMode(it) },
                                    onSearchQueryChange = { q ->
                                        viewModel.updateFilter { it.copy(searchQuery = q) }
                                    },
                                    onUpdateFilter = { viewModel.updateFilter(it) },
                                    onResetFilters = { viewModel.resetFilters() },
                                    onSetPinLocation = { lat, lng, label ->
                                        viewModel.setPinLocation(lat, lng, label)
                                    },
                                    onSearchNearbyFromServer = { lat, lng ->
                                        val serviceIds = uiState.local.selectedServiceIds.toList()
                                            .ifEmpty {
                                                listOfNotNull(
                                                    uiState.local.filter.selectedServiceId
                                                        ?: uiState.services.firstOrNull()?.id
                                                )
                                            }
                                        if (serviceIds.isEmpty()) {
                                            viewModel.showMessage("Aún no hay servicios activos en Firestore para calcular disponibilidad.")
                                        } else {
                                            viewModel.searchNearbyBarbersFromServer(
                                                lat = lat,
                                                lng = lng,
                                                serviceIds = serviceIds,
                                                mode = uiState.local.filter.serviceMode
                                            )
                                        }
                                    },
                                    onOpenBarberProfile = { id ->
                                        navController.navigate(MauriRoutes.barberDetail(id))
                                    },
                                    onOpenShopDetail = { id ->
                                        navController.navigate(MauriRoutes.shopDetail(id))
                                    },
                                    onToggleFavorite = { barber, isFav ->
                                        viewModel.toggleFavorite(barber, isFav)
                                    },
                                    onStartQuickBooking = { mode ->
                                        viewModel.prepareBooking(mode = mode)
                                        navController.navigate(MauriRoutes.ROUTE_BOOKING_FLOW)
                                    },
                                    onOpenLiveTracking = { bookingId ->
                                        navController.navigate(MauriRoutes.liveTracking(bookingId))
                                    },
                                    onShowMessage = { viewModel.showMessage(it) }
                                )
                            }

                            composable(MauriRoutes.ROUTE_SERVICES) {
                                ServicesCatalogScreen(
                                    services = uiState.services,
                                    selectedServiceIds = uiState.local.selectedServiceIds,
                                    currentMode = uiState.local.filter.serviceMode,
                                    settings = uiState.settings,
                                    onToggleService = { viewModel.toggleServiceSelection(it) },
                                    onContinueToBooking = {
                                        navController.navigate(MauriRoutes.ROUTE_BOOKING_FLOW)
                                    }
                                )
                            }

                            composable(MauriRoutes.ROUTE_BOOKINGS) {
                                BookingsHistoryScreen(
                                    activeBookings = uiState.activeBookings,
                                    historyBookings = uiState.historyBookings,
                                    services = uiState.services,
                                    barbers = uiState.approvedBarbers,
                                    reviewedBookingIds = uiState.reviewedBookingIds,
                                    busyAction = uiState.local.busyAction,
                                    onOpenTracking = { id ->
                                        navController.navigate(MauriRoutes.liveTracking(id))
                                    },
                                    onCancelBooking = { id, reason ->
                                        viewModel.cancelBooking(id, reason)
                                    },
                                    onSubmitReview = { bookingId, barberId, rating, comment ->
                                        viewModel.submitReview(bookingId, barberId, rating, comment)
                                    },
                                    onStartNewBooking = {
                                        navController.navigate(MauriRoutes.ROUTE_BOOKING_FLOW)
                                    }
                                )
                            }

                            composable(MauriRoutes.ROUTE_PROFILE) {
                                ProfileScreen(
                                    profile = profileState.profile,
                                    favoritesCount = uiState.favorites.size,
                                    addressesCount = uiState.savedAddresses.size,
                                    unreadNotifsCount = uiState.unreadNotificationsCount,
                                    openTicketsCount = uiState.supportTickets.count { it.status != "RESOLVED" && it.status != "CLOSED" },
                                    isBusy = uiState.local.busyAction == "delete_account",
                                    onUpdateProfile = { name, phone -> viewModel.updateProfile(name, phone) },
                                    onOpenFavorites = { navController.navigate(MauriRoutes.ROUTE_FAVORITES) },
                                    onOpenAddresses = { navController.navigate(MauriRoutes.ROUTE_ADDRESSES) },
                                    onOpenNotifications = { navController.navigate(MauriRoutes.ROUTE_NOTIFICATIONS) },
                                    onOpenSupport = { navController.navigate(MauriRoutes.ROUTE_SUPPORT) },
                                    onOpenLegal = { navController.navigate(MauriRoutes.ROUTE_LEGAL) },
                                    onDeleteAccount = {
                                        viewModel.deleteAccount(onDeleted = onSignOut)
                                    },
                                    onSignOut = onSignOut
                                )
                            }

                            composable(MauriRoutes.ROUTE_BOOKING_FLOW) {
                                BookingFlowScreen(
                                    uiState = uiState,
                                    onBack = { navController.popBackStack() },
                                    onToggleService = { viewModel.toggleServiceSelection(it) },
                                    onCheckNearbyBarbers = { lat, lng, serviceIds, mode, scheduledIso, shopId ->
                                        viewModel.searchNearbyBarbersFromServer(
                                            lat = lat,
                                            lng = lng,
                                            serviceIds = serviceIds,
                                            mode = mode,
                                            scheduledAtIso = scheduledIso,
                                            shopId = shopId
                                        )
                                    },
                                    onSubmitBooking = { serviceIds, mode, shopId, preferredBarberId, paymentMethod, scheduledIso, areaLabel, exactAddress, floorDoor, postalCode, city, exactLat, exactLng, accessNotes, idempotencyKey ->
                                        viewModel.createBooking(
                                            serviceIds = serviceIds,
                                            serviceMode = mode,
                                            shopId = shopId,
                                            preferredBarberId = preferredBarberId,
                                            paymentMethod = paymentMethod,
                                            scheduledAtIso = scheduledIso,
                                            publicAreaLabel = areaLabel,
                                            exactAddress = exactAddress,
                                            floorDoor = floorDoor,
                                            postalCode = postalCode,
                                            city = city,
                                            exactLat = exactLat,
                                            exactLng = exactLng,
                                            accessNotes = accessNotes,
                                            idempotencyKey = idempotencyKey,
                                            onCreated = { created ->
                                                navController.navigate(MauriRoutes.liveTracking(created.bookingId)) {
                                                    popUpTo(MauriRoutes.ROUTE_BOOKING_FLOW) { inclusive = true }
                                                }
                                            }
                                        )
                                    },
                                    onShowMessage = { viewModel.showMessage(it) }
                                )
                            }

                            composable(
                                route = MauriRoutes.ROUTE_BARBER_DETAIL,
                                arguments = listOf(navArgument("barberId") { type = NavType.StringType })
                            ) { backStack ->
                                val barberId = backStack.arguments?.getString("barberId") ?: return@composable
                                val barberFlow = remember(barberId) { viewModel.observeBarberById(barberId) }
                                val reviewsFlow = remember(barberId) { viewModel.observeBarberReviews(barberId) }
                                BarberProfileScreen(
                                    barberId = barberId,
                                    barberFlow = barberFlow,
                                    reviewsFlow = reviewsFlow,
                                    allServices = uiState.services,
                                    isFavorite = barberId in uiState.favoriteBarberIds,
                                    onBack = { navController.popBackStack() },
                                    onToggleFavorite = { b, fav -> viewModel.toggleFavorite(b, fav) },
                                    onBookWithBarber = { b, preferredMode ->
                                        viewModel.prepareBooking(
                                            mode = preferredMode,
                                            barberId = b.id,
                                            shopId = b.shopId,
                                            serviceIds = b.serviceIds.take(1).toSet().ifEmpty { null }
                                        )
                                        navController.navigate(MauriRoutes.ROUTE_BOOKING_FLOW)
                                    }
                                )
                            }

                            composable(
                                route = MauriRoutes.ROUTE_SHOP_DETAIL,
                                arguments = listOf(navArgument("shopId") { type = NavType.StringType })
                            ) { backStack ->
                                val shopId = backStack.arguments?.getString("shopId") ?: return@composable
                                val shop = uiState.shops.firstOrNull { it.id == shopId }
                                val shopBarbers = uiState.approvedBarbers.filter {
                                    it.shopId == shopId &&
                                        BarberApprovalStatus.fromRaw(it.approvalStatus) == BarberApprovalStatus.APPROVED
                                }
                                ShopDetailScreen(
                                    shop = shop,
                                    shopBarbers = shopBarbers,
                                    allServices = uiState.services,
                                    onBack = { navController.popBackStack() },
                                    onOpenBarber = { bId -> navController.navigate(MauriRoutes.barberDetail(bId)) },
                                    onBookAtShop = { s, barberId ->
                                        viewModel.prepareBooking(
                                            mode = ServiceMode.SHOP,
                                            barberId = barberId,
                                            shopId = s.id
                                        )
                                        navController.navigate(MauriRoutes.ROUTE_BOOKING_FLOW)
                                    }
                                )
                            }

                            composable(
                                route = MauriRoutes.ROUTE_LIVE_TRACKING,
                                arguments = listOf(navArgument("bookingId") { type = NavType.StringType })
                            ) { backStack ->
                                val bookingId = backStack.arguments?.getString("bookingId") ?: return@composable
                                val bookingFlow = remember(bookingId) { viewModel.observeBookingById(bookingId) }
                                val addrFlow = remember(bookingId) { viewModel.observeBookingPrivateAddress(bookingId) }
                                val liveBooking by bookingFlow.collectAsStateWithLifecycle(
                                    initialValue = uiState.bookings.firstOrNull { it.id == bookingId }
                                )
                                val privateAddr by addrFlow.collectAsStateWithLifecycle(initialValue = null)
                                val assignedBarberId = liveBooking?.barberId
                                val liveLocFlow = remember(assignedBarberId) {
                                    if (!assignedBarberId.isNullOrBlank()) {
                                        viewModel.observeSingleBarberLocation(assignedBarberId)
                                    } else {
                                        flowOf(null)
                                    }
                                }
                                val liveLoc by liveLocFlow.collectAsStateWithLifecycle(initialValue = null)
                                val assignedBarber = assignedBarberId?.let { id ->
                                    uiState.approvedBarbers.firstOrNull { it.id == id }
                                }
                                LiveTrackingScreen(
                                    booking = liveBooking,
                                    privateAddress = privateAddr,
                                    assignedBarber = assignedBarber,
                                    liveBarberLocation = liveLoc,
                                    allServices = uiState.services,
                                    staleMaxAgeSeconds = uiState.settings.staleLocationMaxAgeSeconds,
                                    isCancelBusy = uiState.local.busyAction == "cancel_$bookingId",
                                    onBack = { navController.popBackStack() },
                                    onCancelBooking = { id, reason -> viewModel.cancelBooking(id, reason) },
                                    onExpireOffer = { id -> viewModel.expireBookingOffer(id) },
                                    onOpenBarberProfile = { bId -> navController.navigate(MauriRoutes.barberDetail(bId)) }
                                )
                            }

                            composable(MauriRoutes.ROUTE_FAVORITES) {
                                FavoritesScreen(
                                    favorites = uiState.favorites,
                                    onBack = { navController.popBackStack() },
                                    onOpenBarber = { bId -> navController.navigate(MauriRoutes.barberDetail(bId)) },
                                    onRemoveFavorite = { bId, name -> viewModel.removeFavoriteById(bId, name) }
                                )
                            }

                            composable(MauriRoutes.ROUTE_ADDRESSES) {
                                SavedAddressesScreen(
                                    addresses = uiState.savedAddresses,
                                    onBack = { navController.popBackStack() },
                                    onSaveAddress = { id, label, exact, floor, cp, city, lat, lng, notes, primary ->
                                        viewModel.saveAddress(id, label, exact, floor, cp, city, lat, lng, notes, primary)
                                    },
                                    onDeleteAddress = { id -> viewModel.deleteAddress(id) }
                                )
                            }

                            composable(MauriRoutes.ROUTE_NOTIFICATIONS) {
                                NotificationsScreen(
                                    notifications = uiState.notifications,
                                    onBack = { navController.popBackStack() },
                                    onMarkRead = { viewModel.markNotificationRead(it) },
                                    onDelete = { viewModel.deleteNotification(it) },
                                    onOpenBooking = { bId -> navController.navigate(MauriRoutes.liveTracking(bId)) }
                                )
                            }

                            composable(MauriRoutes.ROUTE_SUPPORT) {
                                SupportScreen(
                                    tickets = uiState.supportTickets,
                                    supportEmail = uiState.settings.supportEmail,
                                    isBusy = uiState.local.busyAction == "support_ticket",
                                    onBack = { navController.popBackStack() },
                                    onCreateTicket = { cat, subj, desc ->
                                        viewModel.createSupportTicket(cat, subj, desc)
                                    }
                                )
                            }

                            composable(MauriRoutes.ROUTE_LEGAL) {
                                LegalScreen(
                                    supportEmail = uiState.settings.supportEmail,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
