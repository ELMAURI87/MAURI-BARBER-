package com.example.ui.screens.explore

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.location.LocationHelper
import com.example.core.model.BarberFilterState
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.BookingStatus
import com.example.core.model.EnrichedBarberCard
import com.example.core.model.ServiceMode
import com.example.core.model.Shop
import com.example.ui.components.BarberAvatar
import com.example.ui.components.BookingStatusPill
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MapPinItem
import com.example.ui.components.MapPinKind
import com.example.ui.components.MauriBarberMapView
import com.example.ui.components.MauriBrandBadge
import com.example.ui.components.ObsidianCard
import com.example.ui.components.RatingStarsRow
import com.example.ui.screens.auth.mauriTextFieldColors
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.WarmCopper
import com.example.ui.viewmodel.ClientAppUiState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun HomeMapScreen(
    uiState: ClientAppUiState,
    onModeChange: (ServiceMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onUpdateFilter: ((BarberFilterState) -> BarberFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onSetPinLocation: (Double, Double, String) -> Unit,
    onSearchNearbyFromServer: (Double, Double) -> Unit,
    onOpenBarberProfile: (String) -> Unit,
    onOpenShopDetail: (String) -> Unit,
    onToggleFavorite: (BarberProfile, Boolean) -> Unit,
    onStartQuickBooking: (ServiceMode) -> Unit,
    onOpenLiveTracking: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showFiltersSheet by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }

    val centerLat = uiState.effectiveLat ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LAT
    val centerLng = uiState.effectiveLng ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LNG
    val mode = uiState.local.filter.serviceMode
    val barbers = uiState.filteredBarbers
    val shops = uiState.filteredShops

    val pins = remember(centerLat, centerLng, uiState.effectiveLat, mode, barbers, shops) {
        buildList {
            if (uiState.effectiveLat != null && uiState.effectiveLng != null) {
                add(
                    MapPinItem(
                        id = "customer_pin",
                        title = "Tu ubicación",
                        subtitle = uiState.local.pinAreaLabel,
                        lat = uiState.effectiveLat!!,
                        lng = uiState.effectiveLng!!,
                        kind = MapPinKind.CUSTOMER
                    )
                )
            }
            if (mode == ServiceMode.HOME) {
                barbers.forEach { card ->
                    val lat = card.liveLocation?.lat ?: card.profile.baseLat
                    val lng = card.liveLocation?.lng ?: card.profile.baseLng
                    if (lat != null && lng != null) {
                        val priceText = card.startingPriceCents?.let {
                            "Desde ${MauriBarberDomainLogic.formatEuros(it)}"
                        } ?: ""
                        add(
                            MapPinItem(
                                id = card.profile.id,
                                title = card.profile.displayName,
                                subtitle = priceText,
                                lat = lat,
                                lng = lng,
                                kind = MapPinKind.BARBER
                            )
                        )
                    }
                }
            } else {
                shops.forEach { shop ->
                    add(
                        MapPinItem(
                            id = shop.id,
                            title = shop.name,
                            subtitle = shop.address,
                            lat = shop.latitude,
                            lng = shop.longitude,
                            kind = MapPinKind.SHOP
                        )
                    )
                }
            }
        }
    }

    val fetchGps: () -> Unit = {
        scope.launch {
            locating = true
            val coords = LocationHelper.fetchCurrentLocation(context)
            if (coords != null) {
                val resolved = LocationHelper.reverseGeocode(context, coords.first, coords.second)
                onSetPinLocation(
                    coords.first,
                    coords.second,
                    resolved?.publicAreaLabel ?: "Ubicación GPS actual"
                )
                onShowMessage("Ubicación actualizada.")
            } else {
                onShowMessage("No se pudo obtener la señal GPS. Activa la ubicación o toca el mapa.")
            }
            locating = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchGps()
        } else {
            onShowMessage("Permiso de ubicación denegado. Puedes tocar el mapa para elegir tu zona.")
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context) && uiState.effectiveLat == null) {
            fetchGps()
        }
    }

    val activeFilterCount = remember(uiState.local.filter) {
        var c = 0
        if (uiState.local.filter.selectedServiceId != null) c++
        if (uiState.local.filter.maxPriceEuros != null) c++
        if (uiState.local.filter.minRating > 0.0) c++
        if (uiState.local.filter.maxDistanceKm < 25.0) c++
        if (!uiState.local.filter.availableOnly) c++
        c
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        // Dominant full-bleed map occupying the entire viewport
        MauriBarberMapView(
            centerLat = centerLat,
            centerLng = centerLng,
            pins = pins,
            radiusKm = uiState.local.filter.maxDistanceKm,
            allowTapToSelect = true,
            showOfflineBadge = false,
            onMapTapped = { lat, lng ->
                scope.launch {
                    val resolved = LocationHelper.reverseGeocode(context, lat, lng)
                    onSetPinLocation(lat, lng, resolved?.publicAreaLabel ?: "Punto seleccionado")
                }
            },
            onPinSelected = { pin ->
                when (pin.kind) {
                    MapPinKind.BARBER -> onOpenBarberProfile(pin.id)
                    MapPinKind.SHOP -> onOpenShopDetail(pin.id)
                    MapPinKind.CUSTOMER -> Unit
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle top gradient for crisp contrast over map
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.92f),
                            ObsidianVoid.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Subtle bottom gradient anchoring the barber/shop deck
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            ObsidianVoid.copy(alpha = 0.85f),
                            ObsidianVoid
                        )
                    )
                )
        )

        // Floating Header: Brand + Segmented Mode Toggle + Search + Filters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MauriBrandBadge(compact = true)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, HairlineCopper)
                ) {
                    Text(
                        text = if (mode == ServiceMode.HOME) {
                            "${barbers.size} disponibles"
                        } else {
                            "${shops.size} barberías"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Two main modalities: CORTE A DOMICILIO vs RESERVA EN BARBERÍA
            ModeToggleBar(
                selectedMode = mode,
                onModeChange = onModeChange
            )

            // Search bar + Filter chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.local.filter.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("explore_search_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = BurnishedGold
                        )
                    },
                    trailingIcon = {
                        if (uiState.local.filter.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Limpiar búsqueda",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = mauriTextFieldColors()
                )

                Surface(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showFiltersSheet = true }
                        .testTag("open_filters_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (activeFilterCount > 0) AntiqueGoldContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, if (activeFilterCount > 0) BurnishedGold else HairlineSlate)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.filters_title),
                            tint = if (activeFilterCount > 0) ChampagneGold else MaterialTheme.colorScheme.onSurface
                        )
                        if (activeFilterCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(BurnishedGold),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$activeFilterCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnGoldDark,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Live Active Booking Quick Banner
            uiState.primaryActiveBooking?.let { active ->
                val status = BookingStatus.fromRaw(active.status)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenLiveTracking(active.id) }
                        .testTag("active_booking_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reserva activa · Toca para seguir en vivo",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = active.publicAreaLabel.ifBlank { "Seguimiento en tiempo real" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        BookingStatusPill(status = status)
                    }
                }
            }
        }

        // Bottom Controls & Results Carousel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Map utility chips: Use My Location + Server Nearby Search + New Booking CTA
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !locating) {
                            if (LocationHelper.hasLocationPermission(context)) {
                                fetchGps()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                        .testTag("use_my_location_button"),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, HairlineSlate)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (locating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = BurnishedGold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = stringResource(R.string.use_my_location),
                                tint = EmeraldOnline,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Mi GPS",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !uiState.local.searchingNearby) {
                            onSearchNearbyFromServer(centerLat, centerLng)
                        }
                        .testTag("search_nearby_server_button"),
                    shape = RoundedCornerShape(999.dp),
                    color = AntiqueGoldContainer.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.local.searchingNearby) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ChampagneGold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Radar,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.search_nearby_cta),
                            style = MaterialTheme.typography.labelLarge,
                            color = ChampagneGold
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Surface(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onStartQuickBooking(mode) }
                        .testTag("quick_book_button"),
                    shape = RoundedCornerShape(999.dp),
                    color = BurnishedGold
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reservar",
                            style = MaterialTheme.typography.labelLarge,
                            color = OnGoldDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (mode == ServiceMode.HOME) {
                if (barbers.isEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EditorialEmptyStateCard(
                            title = stringResource(R.string.empty_barbers_title),
                            body = stringResource(R.string.empty_barbers_body),
                            showIllustration = false,
                            actionLabel = if (activeFilterCount > 0) "Limpiar filtros" else "Programar reserva",
                            onAction = {
                                if (activeFilterCount > 0) onResetFilters()
                                else onStartQuickBooking(ServiceMode.HOME)
                            }
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("barbers_carousel")
                    ) {
                        items(barbers, key = { it.profile.id }) { card ->
                            BarberMapCard(
                                card = card,
                                onClick = { onOpenBarberProfile(card.profile.id) },
                                onToggleFavorite = { onToggleFavorite(card.profile, card.favorite) }
                            )
                        }
                    }
                }
            } else {
                if (shops.isEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EditorialEmptyStateCard(
                            title = stringResource(R.string.empty_shops_title),
                            body = stringResource(R.string.empty_shops_body),
                            showIllustration = false
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("shops_carousel")
                    ) {
                        items(shops, key = { it.id }) { shop ->
                            val distKm = if (uiState.effectiveLat != null && uiState.effectiveLng != null) {
                                MauriBarberDomainLogic.computeHaversineKm(
                                    uiState.effectiveLat!!,
                                    uiState.effectiveLng!!,
                                    shop.latitude,
                                    shop.longitude
                                )
                            } else null
                            ShopMapCard(
                                shop = shop,
                                distanceKm = distKm,
                                onClick = { onOpenShopDetail(shop.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        BarberFiltersSheet(
            currentFilter = uiState.local.filter,
            services = uiState.services,
            onDismiss = { showFiltersSheet = false },
            onApply = { updated ->
                onUpdateFilter { updated }
                showFiltersSheet = false
            },
            onReset = {
                onResetFilters()
                showFiltersSheet = false
            }
        )
    }
}

@Composable
private fun ModeToggleBar(
    selectedMode: ServiceMode,
    onModeChange: (ServiceMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, HairlineSlate),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(ServiceMode.HOME, stringResource(R.string.mode_home), Icons.Filled.Home),
                Triple(ServiceMode.SHOP, stringResource(R.string.mode_shop), Icons.Filled.Storefront)
            ).forEach { (mode, label, icon) ->
                val selected = selectedMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) AntiqueGoldContainer else Color.Transparent
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) BurnishedGold else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onModeChange(mode) }
                        .testTag("mode_toggle_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarberMapCard(
    card: EnrichedBarberCard,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    ObsidianCard(
        modifier = Modifier
            .width(292.dp)
            .testTag("barber_card_${card.profile.id}"),
        copperBorder = true,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BarberAvatar(
                    photoUrl = card.profile.photoUrl,
                    displayName = card.profile.displayName,
                    size = 52.dp,
                    onlineDot = card.profile.online || (card.liveLocation?.online == true)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.profile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RatingStarsRow(
                            rating = card.profile.ratingAvg,
                            count = card.profile.ratingCount
                        )
                        if (card.distanceKm != null) {
                            Text(
                                text = "· ${MauriBarberDomainLogic.formatDistanceKm(card.distanceKm)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(40.dp).testTag("fav_button_${card.profile.id}")
                ) {
                    Icon(
                        imageVector = if (card.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (card.favorite) "Quitar de favoritos" else "Guardar en favoritos",
                        tint = if (card.favorite) WarmCopper else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (card.offeredServices.isNotEmpty()) {
                Text(
                    text = card.offeredServices.take(3).joinToString(" · ") { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = card.startingPriceCents?.let {
                        "Desde ${MauriBarberDomainLogic.formatEuros(it)}"
                    } ?: "Precio según servicio",
                    style = MaterialTheme.typography.titleSmall,
                    color = ChampagneGold,
                    fontWeight = FontWeight.Bold
                )
                if (card.etaMinutes != null && card.etaMinutes > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = CopperHighlight,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "~${card.etaMinutes} min",
                            style = MaterialTheme.typography.labelMedium,
                            color = CopperHighlight
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopMapCard(
    shop: Shop,
    distanceKm: Double?,
    onClick: () -> Unit
) {
    ObsidianCard(
        modifier = Modifier
            .width(288.dp)
            .testTag("shop_card_${shop.id}"),
        copperBorder = shop.verified,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Storefront,
                    contentDescription = null,
                    tint = BurnishedGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = shop.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (shop.verified) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = "Barbería verificada",
                        tint = EmeraldOnline,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "${shop.address}, ${shop.city}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = shop.openingHours.entries.firstOrNull()?.let { "${it.key}: ${it.value}" }
                        ?: "Consultar horario",
                    style = MaterialTheme.typography.labelSmall,
                    color = CopperHighlight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (distanceKm != null) {
                    Text(
                        text = MauriBarberDomainLogic.formatDistanceKm(distanceKm),
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarberFiltersSheet(
    currentFilter: BarberFilterState,
    services: List<BarberService>,
    onDismiss: () -> Unit,
    onApply: (BarberFilterState) -> Unit,
    onReset: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedServiceId by remember { mutableStateOf(currentFilter.selectedServiceId) }
    var maxPriceSlider by remember { mutableFloatStateOf((currentFilter.maxPriceEuros ?: 100).toFloat()) }
    var limitPrice by remember { mutableStateOf(currentFilter.maxPriceEuros != null) }
    var minRating by remember { mutableStateOf(currentFilter.minRating) }
    var maxDistance by remember { mutableFloatStateOf(currentFilter.maxDistanceKm.toFloat()) }
    var availableOnly by remember { mutableStateOf(currentFilter.availableOnly) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.filters_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onReset, modifier = Modifier.testTag("filters_reset_button")) {
                    Text(stringResource(R.string.filters_reset), color = WarmCopper)
                }
            }

            // Availability toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Solo disponibles ahora", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Nunca se muestran barberos desconectados, suspendidos o pendientes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = availableOnly,
                    onCheckedChange = { availableOnly = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = OnGoldDark, checkedTrackColor = BurnishedGold)
                )
            }

            // Service filter chips
            if (services.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tipo de servicio", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedServiceId == null,
                                onClick = { selectedServiceId = null },
                                label = { Text("Todos") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGoldContainer,
                                    selectedLabelColor = ChampagneGold
                                )
                            )
                        }
                        items(services, key = { it.id }) { svc ->
                            FilterChip(
                                selected = selectedServiceId == svc.id,
                                onClick = { selectedServiceId = if (selectedServiceId == svc.id) null else svc.id },
                                label = { Text(svc.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGoldContainer,
                                    selectedLabelColor = ChampagneGold
                                )
                            )
                        }
                    }
                }
            }

            // Min rating
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Valoración mínima", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.0 to "Todas", 3.5 to "3,5★+", 4.0 to "4,0★+", 4.5 to "4,5★+").forEach { (valRating, label) ->
                        FilterChip(
                            selected = minRating == valRating,
                            onClick = { minRating = valRating },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AntiqueGoldContainer,
                                selectedLabelColor = ChampagneGold
                            )
                        )
                    }
                }
            }

            // Distance radius slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Distancia máxima", style = MaterialTheme.typography.titleSmall)
                    Text("${maxDistance.roundToInt()} km", color = ChampagneGold, style = MaterialTheme.typography.titleSmall)
                }
                Slider(
                    value = maxDistance,
                    onValueChange = { maxDistance = it },
                    valueRange = 2f..50f,
                    colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = BurnishedGold)
                )
            }

            // Max price slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Precio inicial máximo", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (limitPrice) "${maxPriceSlider.roundToInt()} €" else "Sin límite",
                            color = ChampagneGold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Switch(
                            checked = limitPrice,
                            onCheckedChange = { limitPrice = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = OnGoldDark, checkedTrackColor = BurnishedGold)
                        )
                    }
                }
                if (limitPrice) {
                    Slider(
                        value = maxPriceSlider,
                        onValueChange = { maxPriceSlider = it },
                        valueRange = 10f..150f,
                        colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = BurnishedGold)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineSlate)
                ) {
                    Text("Cancelar", color = MaterialTheme.colorScheme.onSurface)
                }
                GoldPrimaryButton(
                    text = stringResource(R.string.filters_apply),
                    modifier = Modifier.weight(1.5f),
                    testTag = "filters_apply_button",
                    onClick = {
                        onApply(
                            currentFilter.copy(
                                selectedServiceId = selectedServiceId,
                                maxPriceEuros = if (limitPrice) maxPriceSlider.roundToInt() else null,
                                minRating = minRating,
                                maxDistanceKm = maxDistance.roundToInt().toDouble(),
                                availableOnly = availableOnly
                            )
                        )
                    }
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
