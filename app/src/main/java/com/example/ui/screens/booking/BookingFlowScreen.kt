package com.example.ui.screens.booking

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.location.LocationHelper
import com.example.core.model.PaymentMethod
import com.example.core.model.ServiceMode
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MapPinItem
import com.example.ui.components.MapPinKind
import com.example.ui.components.MauriBarberMapView
import com.example.ui.components.ObsidianCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.screens.auth.mauriTextFieldColors
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper
import com.example.ui.viewmodel.ClientAppUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingFlowScreen(
    uiState: ClientAppUiState,
    onBack: () -> Unit,
    onToggleService: (String) -> Unit,
    onCheckNearbyBarbers: (lat: Double, lng: Double, serviceIds: List<String>, mode: ServiceMode, scheduledIso: String?, shopId: String?) -> Unit,
    onSubmitBooking: (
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
        idempotencyKey: String
    ) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableStateOf(uiState.local.filter.serviceMode) }
    var selectedShopId by rememberSaveable {
        mutableStateOf(uiState.local.preselectedShopId ?: uiState.shops.firstOrNull()?.id)
    }
    var immediate by rememberSaveable { mutableStateOf(true) }
    var scheduledDateMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis() + 3_600_000L) }
    var scheduledHour by rememberSaveable {
        mutableIntStateOf((Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(21))
    }
    var scheduledMinute by rememberSaveable { mutableIntStateOf(0) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val primarySaved = remember(uiState.savedAddresses) {
        uiState.savedAddresses.firstOrNull { it.primary } ?: uiState.savedAddresses.firstOrNull()
    }
    var exactAddress by rememberSaveable { mutableStateOf(primarySaved?.exactAddress ?: "") }
    var floorDoor by rememberSaveable { mutableStateOf(primarySaved?.floorDoor ?: "") }
    var postalCode by rememberSaveable { mutableStateOf(primarySaved?.postalCode ?: "") }
    var city by rememberSaveable { mutableStateOf(primarySaved?.city ?: "") }
    var accessNotes by rememberSaveable { mutableStateOf(primarySaved?.accessNotes ?: "") }
    var publicAreaLabel by rememberSaveable {
        mutableStateOf(
            uiState.local.pinAreaLabel.ifBlank { primarySaved?.city ?: "" }
        )
    }
    var pinLat by rememberSaveable {
        mutableDoubleStateOf(
            uiState.effectiveLat ?: primarySaved?.latitude ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LAT
        )
    }
    var pinLng by rememberSaveable {
        mutableDoubleStateOf(
            uiState.effectiveLng ?: primarySaved?.longitude ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LNG
        )
    }
    val paymentMethod = PaymentMethod.CASH
    var locating by remember { mutableStateOf(false) }
    val idempotencyKey = rememberSaveable { UUID.randomUUID().toString() }

    val availableServices = remember(uiState.services, mode) {
        uiState.services.filter { it.allowedModes.contains(mode.name) }
    }
    val selectedServices = remember(availableServices, uiState.local.selectedServiceIds) {
        availableServices.filter { it.id in uiState.local.selectedServiceIds }
    }
    val pricing = remember(selectedServices, mode, uiState.settings) {
        MauriBarberDomainLogic.calculatePricing(selectedServices, mode, uiState.settings)
    }
    val selectedShop = remember(uiState.shops, selectedShopId) {
        uiState.shops.firstOrNull { it.id == selectedShopId }
    }

    val scheduledCalendar = remember(immediate, scheduledDateMillis, scheduledHour, scheduledMinute) {
        Calendar.getInstance().apply {
            if (immediate) {
                timeInMillis = System.currentTimeMillis() + 60_000L
            } else {
                timeInMillis = scheduledDateMillis
                set(Calendar.HOUR_OF_DAY, scheduledHour)
                set(Calendar.MINUTE, scheduledMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }
    val scheduledAtIso = remember(scheduledCalendar.timeInMillis) {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(scheduledCalendar.timeInMillis))
    }
    val scheduledLabelEs = remember(immediate, scheduledCalendar.timeInMillis) {
        if (immediate) "Ahora mismo (inmediato)"
        else SimpleDateFormat("EEE d MMM · HH:mm", Locale.Builder().setLanguage("es").setRegion("ES").build())
            .format(Date(scheduledCalendar.timeInMillis))
    }

    val resolveFromCoords: (Double, Double) -> Unit = { lat, lng ->
        pinLat = lat
        pinLng = lng
        scope.launch {
            val resolved = LocationHelper.reverseGeocode(context, lat, lng)
            if (resolved != null) {
                if (resolved.exactAddress.isNotBlank()) exactAddress = resolved.exactAddress
                if (resolved.postalCode.isNotBlank()) postalCode = resolved.postalCode
                if (resolved.city.isNotBlank()) city = resolved.city
                publicAreaLabel = resolved.publicAreaLabel
            }
        }
    }

    val fetchGps: () -> Unit = {
        scope.launch {
            locating = true
            val coords = LocationHelper.fetchCurrentLocation(context)
            if (coords != null) {
                resolveFromCoords(coords.first, coords.second)
            } else {
                onShowMessage("No se pudo obtener ubicación GPS. Mueve el marcador en el mapa o escribe tu dirección.")
            }
            locating = false
        }
    }
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            res[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchGps()
        }
    }

    val hasExplicitHomeLocation = mode == ServiceMode.SHOP || (uiState.local.pinLat != null && uiState.local.pinLng != null)
    val addressValid = if (mode == ServiceMode.SHOP) {
        selectedShop != null
    } else {
        exactAddress.trim().length >= 5 &&
            MauriBarberDomainLogic.isValidSpanishPostalCode(postalCode) &&
            city.trim().length >= 2 &&
            hasExplicitHomeLocation &&
            MauriBarberDomainLogic.isWithinSpainBounds(pinLat, pinLng)
    }

    val scheduledTimeValid = immediate ||
        scheduledCalendar.timeInMillis >= System.currentTimeMillis() + 5 * 60_000L
    val isSubmitting = uiState.local.busyAction == "create_booking"
    val canConfirm = selectedServices.isNotEmpty() && addressValid && scheduledTimeValid && !isSubmitting

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            ScreenTopBar(
                title = stringResource(R.string.booking_title),
                subtitle = if (mode == ServiceMode.HOME) "Corte a domicilio · EUR" else "Cita en barbería · EUR",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Step 1: Modality
                item {
                    SectionHeading("1. Modalidad del servicio")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            Triple(ServiceMode.HOME, "A domicilio", Icons.Filled.Home),
                            Triple(ServiceMode.SHOP, "En barbería", Icons.Filled.Storefront)
                        ).forEach { (itemMode, label, icon) ->
                            val selected = mode == itemMode
                            ObsidianCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("booking_mode_${itemMode.name.lowercase()}"),
                                copperBorder = selected,
                                onClick = { mode = itemMode }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 2: Services (dynamic from Firestore)
                item {
                    SectionHeading("2. Servicios (precios del servidor)")
                    Spacer(modifier = Modifier.height(8.dp))
                    if (availableServices.isEmpty()) {
                        EditorialEmptyStateCard(
                            title = stringResource(R.string.empty_services_title),
                            body = stringResource(R.string.empty_services_body),
                            showIllustration = false
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            availableServices.forEach { svc ->
                                val selected = svc.id in uiState.local.selectedServiceIds
                                ObsidianCard(
                                    copperBorder = selected,
                                    onClick = { onToggleService(svc.id) },
                                    modifier = Modifier.testTag("booking_service_${svc.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(svc.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${svc.durationMinutes} min",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = MauriBarberDomainLogic.formatEuros(svc.basePriceCents),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = ChampagneGold,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = "Seleccionado",
                                                    tint = BurnishedGold,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 3: Schedule (immediate vs date/time)
                item {
                    SectionHeading("3. Cuándo lo necesitas")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = immediate,
                            onClick = { immediate = true },
                            label = { Text(stringResource(R.string.booking_immediate)) },
                            leadingIcon = { Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("schedule_immediate_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AntiqueGoldContainer,
                                selectedLabelColor = ChampagneGold
                            )
                        )
                        FilterChip(
                            selected = !immediate,
                            onClick = {
                                immediate = false
                                showDatePicker = true
                            },
                            label = { Text(stringResource(R.string.booking_scheduled)) },
                            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("schedule_later_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AntiqueGoldContainer,
                                selectedLabelColor = ChampagneGold
                            )
                        )
                    }
                    if (!immediate) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                border = BorderStroke(1.dp, HairlineCopper)
                            ) {
                                Text("Cambiar fecha", color = ChampagneGold)
                            }
                            OutlinedButton(
                                onClick = { showTimePicker = true },
                                border = BorderStroke(1.dp, HairlineCopper)
                            ) {
                                Text("Cambiar hora", color = ChampagneGold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Hora seleccionada: $scheduledLabelEs",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (scheduledTimeValid) CopperHighlight else MaterialTheme.colorScheme.error
                    )
                    if (!scheduledTimeValid) {
                        Text(
                            text = "Selecciona una fecha y hora futura (al menos 5 min de antelación).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Step 4: Address (HOME) or Shop selector (SHOP)
                item {
                    if (mode == ServiceMode.HOME) {
                        SectionHeading("4. Dirección exacta (privada hasta aceptación)")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tu dirección completa permanece oculta y solo se comparte con el barbero que acepte tu reserva.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        if (uiState.savedAddresses.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(uiState.savedAddresses, key = { it.id }) { addr ->
                                    FilterChip(
                                        selected = exactAddress == addr.exactAddress && postalCode == addr.postalCode,
                                        onClick = {
                                            exactAddress = addr.exactAddress
                                            floorDoor = addr.floorDoor ?: ""
                                            postalCode = addr.postalCode
                                            city = addr.city
                                            accessNotes = addr.accessNotes ?: ""
                                            pinLat = addr.latitude
                                            pinLng = addr.longitude
                                            publicAreaLabel = addr.city
                                        },
                                        label = { Text(addr.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AntiqueGoldContainer,
                                            selectedLabelColor = ChampagneGold
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Interactive pin picker map
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            MauriBarberMapView(
                                centerLat = pinLat,
                                centerLng = pinLng,
                                pins = listOf(
                                    MapPinItem(
                                        id = "destination",
                                        title = "Dirección del servicio",
                                        lat = pinLat,
                                        lng = pinLng,
                                        kind = MapPinKind.CUSTOMER
                                    )
                                ),
                                allowTapToSelect = true,
                                showOfflineBadge = true,
                                onMapTapped = { lat, lng -> resolveFromCoords(lat, lng) },
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !locating) {
                                        if (LocationHelper.hasLocationPermission(context)) {
                                            fetchGps()
                                        } else {
                                            locationLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        }
                                    }
                                    .testTag("booking_use_gps_button"),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, HairlineCopper)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (locating) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BurnishedGold)
                                    } else {
                                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(15.dp))
                                    }
                                    Text("Usar mi GPS", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = exactAddress,
                            onValueChange = { exactAddress = it.take(200) },
                            modifier = Modifier.fillMaxWidth().testTag("booking_address_input"),
                            label = { Text("Calle y número") },
                            placeholder = { Text("Calle Gran Vía 42") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = mauriTextFieldColors()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = floorDoor,
                                onValueChange = { floorDoor = it.take(40) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Piso / Puerta") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = mauriTextFieldColors()
                            )
                            OutlinedTextField(
                                value = postalCode,
                                onValueChange = { postalCode = it.filter { c -> c.isDigit() }.take(5) },
                                modifier = Modifier.weight(1f).testTag("booking_postal_input"),
                                label = { Text("C.P. (España)") },
                                placeholder = { Text("28013") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                colors = mauriTextFieldColors()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it.take(80) },
                            modifier = Modifier.fillMaxWidth().testTag("booking_city_input"),
                            label = { Text("Ciudad") },
                            placeholder = { Text("Madrid") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = mauriTextFieldColors()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = accessNotes,
                            onValueChange = { accessNotes = it.take(300) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Indicaciones de acceso (opcional)") },
                            placeholder = { Text("Portero automático 2B, patio interior…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            colors = mauriTextFieldColors()
                        )
                    } else {
                        SectionHeading("4. Selecciona barbería")
                        Spacer(modifier = Modifier.height(8.dp))
                        if (uiState.shops.isEmpty()) {
                            EditorialEmptyStateCard(
                                title = stringResource(R.string.empty_shops_title),
                                body = stringResource(R.string.empty_shops_body),
                                showIllustration = false
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.shops.forEach { shop ->
                                    val selected = shop.id == selectedShopId
                                    ObsidianCard(
                                        copperBorder = selected,
                                        onClick = { selectedShopId = shop.id }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(shop.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = "${shop.address}, ${shop.postalCode} ${shop.city}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (selected) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = BurnishedGold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional server availability check
                item {
                    val targetLat = if (mode == ServiceMode.SHOP && selectedShop != null) selectedShop.latitude else pinLat
                    val targetLng = if (mode == ServiceMode.SHOP && selectedShop != null) selectedShop.longitude else pinLng
                    OutlinedButton(
                        enabled = selectedServices.isNotEmpty() && !uiState.local.searchingNearby,
                        onClick = {
                            onCheckNearbyBarbers(
                                targetLat,
                                targetLng,
                                selectedServices.map { it.id },
                                mode,
                                scheduledAtIso,
                                if (mode == ServiceMode.SHOP) selectedShop?.id else null
                            )
                        },
                        border = BorderStroke(1.dp, HairlineCopper),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("booking_check_availability_button")
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (uiState.local.searchingNearby) {
                                "Consultando profesionales disponibles…"
                            } else if (uiState.local.nearbySearchError != null) {
                                "Error: ${uiState.local.nearbySearchError}"
                            } else {
                                "Comprobar barberos cercanos (${uiState.local.routeMatches.size} encontrados)"
                            },
                            color = ChampagneGold
                        )
                    }
                }

                // Step 5: Payment Method (Cash only)
                item {
                    SectionHeading("5. Método de pago")
                    Spacer(modifier = Modifier.height(8.dp))
                    PaymentOptionCard(
                        title = stringResource(R.string.payment_cash),
                        subtitle = stringResource(R.string.payment_cash_note),
                        icon = Icons.Filled.Payments,
                        selected = true,
                        testTag = "payment_method_cash",
                        onClick = {}
                    )
                }

                // Step 6: Transparent EUR Breakdown (recalculated authoritatively on server)
                item {
                    SectionHeading("6. Resumen económico (EUR)")
                    Spacer(modifier = Modifier.height(8.dp))
                    ObsidianCard(copperBorder = true) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceRow("Subtotal servicios", MauriBarberDomainLogic.formatEuros(pricing.subtotalCents))
                            if (mode == ServiceMode.HOME) {
                                PriceRow("Desplazamiento a domicilio", MauriBarberDomainLogic.formatEuros(pricing.homeFeeCents))
                            }
                            PriceRow("Duración estimada", "${pricing.estimatedDurationMinutes} min")
                            HorizontalDivider(color = HairlineSlate)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total estimado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = MauriBarberDomainLogic.formatEuros(pricing.totalCents),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ChampagneGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "El servidor recalcula y valida el precio oficial al crear tu reserva.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(14.dp)) }
            }

            Surface(color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, HairlineSlate)) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    GoldPrimaryButton(
                        text = if (pricing.totalCents > 0L) {
                            "${stringResource(R.string.booking_confirm_cta)} · ${MauriBarberDomainLogic.formatEuros(pricing.totalCents)}"
                        } else {
                            stringResource(R.string.booking_confirm_cta)
                        },
                        enabled = canConfirm,
                        loading = isSubmitting,
                        testTag = "confirm_booking_button",
                        onClick = {
                            if (mode == ServiceMode.SHOP && selectedShop != null) {
                                onSubmitBooking(
                                    selectedServices.map { it.id },
                                    ServiceMode.SHOP,
                                    selectedShop.id,
                                    uiState.local.preselectedBarberId,
                                    paymentMethod,
                                    scheduledAtIso,
                                    "${selectedShop.name}, ${selectedShop.city}",
                                    selectedShop.address,
                                    null,
                                    selectedShop.postalCode,
                                    selectedShop.city,
                                    selectedShop.latitude,
                                    selectedShop.longitude,
                                    null,
                                    idempotencyKey
                                )
                            } else {
                                val area = publicAreaLabel.ifBlank { city.trim() }
                                onSubmitBooking(
                                    selectedServices.map { it.id },
                                    ServiceMode.HOME,
                                    null,
                                    uiState.local.preselectedBarberId,
                                    paymentMethod,
                                    scheduledAtIso,
                                    area,
                                    exactAddress.trim(),
                                    floorDoor.trim().takeIf { it.isNotEmpty() },
                                    postalCode.trim(),
                                    city.trim(),
                                    pinLat,
                                    pinLng,
                                    accessNotes.trim().takeIf { it.isNotEmpty() },
                                    idempotencyKey
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = scheduledDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { scheduledDateMillis = it }
                    showDatePicker = false
                    showTimePicker = true
                }) {
                    Text("Siguiente", color = BurnishedGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = scheduledHour,
            initialMinute = scheduledMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Selecciona hora") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    scheduledHour = timeState.hour
                    scheduledMinute = timeState.minute
                    showTimePicker = false
                }) {
                    Text("Aceptar", color = BurnishedGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = WarmCopper,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun PaymentOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    ObsidianCard(
        copperBorder = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = BurnishedGold)
            }
        }
    }
}

@Composable
private fun PriceRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
