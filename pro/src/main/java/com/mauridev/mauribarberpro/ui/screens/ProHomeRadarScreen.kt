package com.mauridev.mauribarberpro.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Euro
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.HeartbeatHealth
import com.mauridev.mauribarberpro.data.model.LocationTelemetryState
import com.mauridev.mauribarberpro.data.model.PlatformSettings
import com.mauridev.mauribarberpro.data.model.ProEarningsSummary
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.components.ProMapView
import com.mauridev.mauribarberpro.ui.theme.ProAmber
import com.mauridev.mauribarberpro.ui.theme.ProCopper
import com.mauridev.mauribarberpro.ui.theme.ProCrimson
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProEmeraldDark
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated
import kotlinx.coroutines.delay

@Composable
fun ProHomeRadarScreen(
    barberProfile: BarberProfile,
    telemetry: LocationTelemetryState,
    previewLat: Double? = null,
    previewLng: Double? = null,
    earningsSummary: ProEarningsSummary,
    incomingOffer: BookingRecord?,
    activeBooking: BookingRecord?,
    settings: PlatformSettings,
    isTogglingAvailability: Boolean,
    isRespondingOffer: Boolean,
    onToggleAvailability: (Boolean) -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onAcceptOffer: (String) -> Unit,
    onRejectOffer: (String) -> Unit,
    onExpireOffer: (String) -> Unit,
    onOpenActiveJob: () -> Unit,
    onOpenRadiusSettings: () -> Unit,
    onRefreshMyLocation: () -> Unit = {}
) {
    val context = LocalContext.current
    var showLocationRationale by remember { mutableStateOf(false) }
    var showBgLocationRationale by remember { mutableStateOf(false) }

    val hasFineLocation = {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
    val hasAnyLocation = {
        hasFineLocation() || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (hasAnyLocation()) {
            onRefreshMyLocation()
        }
    }

    val hasBackgroundLocation = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    val bgLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onToggleAvailability(true)
    }

    val fgPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted) {
            onRefreshMyLocation()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocation()) {
                showBgLocationRationale = true
            } else {
                onToggleAvailability(true)
            }
        }
    }

    val isAvailableNow = barberProfile.online && barberProfile.available && !barberProfile.availabilityPaused
    val effectiveBarberLat = telemetry.lat ?: previewLat ?: barberProfile.baseLat
    val effectiveBarberLng = telemetry.lng ?: previewLng ?: barberProfile.baseLng

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Fullscreen dark-luxury map
        ProMapView(
            barberLat = effectiveBarberLat,
            barberLng = effectiveBarberLng,
            isAvailable = isAvailableNow,
            radiusKm = barberProfile.maxRadiusKm,
            destinationLat = incomingOffer?.approximateLat ?: activeBooking?.approximateLat,
            destinationLng = incomingOffer?.approximateLng ?: activeBooking?.approximateLng,
            destinationLabel = incomingOffer?.publicAreaLabel ?: activeBooking?.publicAreaLabel,
            showRouteLine = activeBooking != null,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top floating telemetry + daily earnings HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Daily Earnings Pill
                Surface(
                    color = ProSurfaceDark.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ProGold.copy(alpha = 0.45f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Euro, contentDescription = null, tint = ProGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Hoy ${ProDomainLogic.formatEuro(earningsSummary.dailyNetCents)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // GPS & Heartbeat Status Pill
                val (hbColor, hbIcon, hbLabel) = when {
                    !telemetry.isNetworkConnected -> Triple(ProCrimson, Icons.Filled.SignalWifiOff, "Sin red")
                    telemetry.heartbeat == HeartbeatHealth.RECONNECTING -> Triple(ProAmber, Icons.Filled.Wifi, "Reconectando...")
                    telemetry.heartbeat == HeartbeatHealth.EXPIRED -> Triple(ProCrimson, Icons.Filled.GpsOff, "GPS expirado")
                    telemetry.isTracking && telemetry.isEnRouteMode -> Triple(ProGold, Icons.Filled.GpsFixed, "GPS · 5-10s")
                    telemetry.isTracking -> Triple(ProEmerald, Icons.Filled.GpsFixed, "GPS · 30s")
                    else -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.GpsOff, "GPS en pausa")
                }

                Surface(
                    onClick = {
                        if (hasAnyLocation()) {
                            onRefreshMyLocation()
                        } else {
                            showLocationRationale = true
                        }
                    },
                    color = ProSurfaceDark.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, hbColor.copy(alpha = 0.5f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(hbIcon, contentDescription = "Estado GPS", tint = hbColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = hbLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = hbColor
                        )
                    }
                }
            }

            // Active Service Quick Banner (if barber already has an accepted booking)
            if (activeBooking != null && incomingOffer == null) {
                Card(
                    onClick = onOpenActiveJob,
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark.copy(alpha = 0.96f)),
                    border = BorderStroke(1.5.dp, ProGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_active_job_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SERVICIO ACTIVO · ${ProDomainLogic.bookingStatusLabelEs(activeBooking.status).uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ProGold
                            )
                            Text(
                                text = activeBooking.serviceNamesSnapshot.joinToString(", ").ifBlank { "Servicio Mauri Barber" },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${activeBooking.publicAreaLabel} · ${ProDomainLogic.formatEuro(activeBooking.totalCents)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onOpenActiveJob) {
                            Text("Abrir ruta")
                        }
                    }
                }
            }
        }

        // 3. Bottom Command Dock OR Incoming Offer Full-Attention Card
        if (incomingOffer != null) {
            IncomingOfferOverlayCard(
                offer = incomingOffer,
                barberLat = effectiveBarberLat,
                barberLng = effectiveBarberLng,
                defaultTimeoutSec = settings.offerTimeoutSeconds,
                isSubmitting = isRespondingOffer,
                onAccept = { onAcceptOffer(incomingOffer.id) },
                onReject = { onRejectOffer(incomingOffer.id) },
                onExpired = { onExpireOffer(incomingOffer.id) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark.copy(alpha = 0.97f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isAvailableNow -> ProEmerald
                                            barberProfile.availabilityPaused -> ProAmber
                                            else -> ProCrimson
                                        }
                                    )
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = when {
                                        isAvailableNow -> "Conectado y visible en el mapa"
                                        barberProfile.availabilityPaused -> "Disponibilidad pausada"
                                        else -> "Desconectado · Sin seguimiento GPS"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isAvailableNow) {
                                        "Recibiendo solicitudes en un radio de ${barberProfile.maxRadiusKm.toInt()} km"
                                    } else {
                                        "Activa tu disponibilidad para aparecer a clientes cercanos"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        TextButton(onClick = onOpenRadiusSettings) {
                            Text("${barberProfile.maxRadiusKm.toInt()} km", color = ProGold)
                        }
                    }

                    // GIANT Ergonomic Driver Switch: ESTOY DISPONIBLE / NO ESTOY DISPONIBLE
                    Button(
                        onClick = {
                            if (isAvailableNow) {
                                onToggleAvailability(false)
                            } else {
                                if (!hasFineLocation()) {
                                    showLocationRationale = true
                                } else {
                                    onToggleAvailability(true)
                                }
                            }
                        },
                        enabled = !isTogglingAvailability,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAvailableNow) ProCrimson else ProEmerald,
                            contentColor = if (isAvailableNow) Color.White else ProObsidian
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .testTag("pro_availability_toggle_button")
                    ) {
                        if (isTogglingAvailability) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = if (isAvailableNow) Color.White else ProObsidian
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (isAvailableNow) "NO ESTOY DISPONIBLE" else "ESTOY DISPONIBLE",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    if (barberProfile.online) {
                        OutlinedButton(
                            onClick = { onTogglePause(!barberProfile.availabilityPaused) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pro_pause_availability_button")
                        ) {
                            Icon(
                                imageVector = if (barberProfile.availabilityPaused) Icons.Filled.PlayArrow else Icons.Filled.PauseCircle,
                                contentDescription = null,
                                tint = ProAmber
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (barberProfile.availabilityPaused) {
                                    "Reanudar recepción de solicitudes"
                                } else {
                                    "Pausar temporalmente las solicitudes"
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Play-Policy Compliant Foreground Location Rationale Dialog
    if (showLocationRationale) {
        AlertDialog(
            onDismissRequest = { showLocationRationale = false },
            title = { Text("Ubicación GPS para trabajar") },
            text = {
                Text(
                    "MAURI BARBER PRO utiliza tu GPS únicamente cuando activas 'ESTOY DISPONIBLE' o durante un desplazamiento de un servicio aceptado. Nunca realizamos seguimiento oculto y verás siempre una notificación activa para desconectarte con un toque."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showLocationRationale = false
                    val perms = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    fgPermissionsLauncher.launch(perms.toTypedArray())
                }) {
                    Text("Permitir ubicación")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationRationale = false }) {
                    Text("Ahora no")
                }
            }
        )
    }

    // Just-in-time Background Location Rationale (Android 10+)
    if (showBgLocationRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        AlertDialog(
            onDismissRequest = {
                showBgLocationRationale = false
                onToggleAvailability(true)
            },
            title = { Text("GPS con pantalla apagada") },
            text = {
                Text(
                    "Para mantener tu disponibilidad y actualizar tu llegada al cliente aunque bloquees el teléfono o uses Google Maps, puedes conceder ubicación 'Permitir siempre'. El servicio en primer plano se detendrá automáticamente al desconectarte."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showBgLocationRationale = false
                    bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) {
                    Text("Configurar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBgLocationRationale = false
                    onToggleAvailability(true)
                }) {
                    Text("Solo en uso")
                }
            }
        )
    }
}

@Composable
private fun IncomingOfferOverlayCard(
    offer: BookingRecord,
    barberLat: Double?,
    barberLng: Double?,
    defaultTimeoutSec: Int,
    isSubmitting: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onExpired: () -> Unit,
    modifier: Modifier = Modifier
) {
    val expiresAtMs = offer.offerExpiresAt?.toDate()?.time
        ?: (System.currentTimeMillis() + defaultTimeoutSec * 1000L)
    var remainingSec by remember(offer.id, expiresAtMs) {
        mutableLongStateOf(((expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }

    LaunchedEffect(offer.id, expiresAtMs) {
        while (true) {
            val left = ((expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            remainingSec = left
            if (left <= 0L) {
                onExpired()
                break
            }
            delay(1000L)
        }
    }

    val distanceKm = if (barberLat != null && barberLng != null) {
        ProDomainLogic.haversineKm(barberLat, barberLng, offer.approximateLat, offer.approximateLng)
    } else null
    val etaMin = distanceKm?.let { ProDomainLogic.estimateDrivingMinutes(it) }
    val progress = (remainingSec.toFloat() / defaultTimeoutSec.coerceAtLeast(15).toFloat()).coerceIn(0f, 1f)

    Card(
        colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
        border = BorderStroke(2.dp, ProGold),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = ProGold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "NUEVA SOLICITUD",
                        style = MaterialTheme.typography.titleMedium,
                        color = ProGold
                    )
                }
                Surface(
                    color = if (remainingSec <= 10) ProCrimson.copy(alpha = 0.2f) else ProGold.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${remainingSec}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (remainingSec <= 10) ProCrimson else ProGold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                color = if (remainingSec <= 10) ProCrimson else ProGold,
                trackColor = ProSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            Text(
                text = offer.serviceNamesSnapshot.joinToString(" + ").ifBlank { "Servicio de barbería" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Precio total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = ProDomainLogic.formatEuro(offer.totalCents),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ProEmerald
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Tu neto estimado", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = ProDomainLogic.formatEuro(offer.barberNetCents),
                        style = MaterialTheme.typography.titleLarge,
                        color = ProGold
                    )
                }
            }

            Surface(
                color = ProSurfaceElevated,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = ProCopper, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Zona: ${offer.publicAreaLabel.ifBlank { "Zona cercana" }} (dirección exacta tras aceptar)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = ProGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = buildString {
                                append(if (offer.serviceMode == "HOME") "A domicilio" else "En local")
                                if (distanceKm != null && etaMin != null) {
                                    append(" · %.1f km (~%d min)".format(distanceKm, etaMin))
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AccessTime, contentDescription = null, tint = ProGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        val schedMs = offer.scheduledAt?.toDate()?.time ?: 0L
                        val payLabel = if (offer.paymentMethod == "CASH") "Efectivo" else "Pago online"
                        Text(
                            text = "${ProDomainLogic.formatDateTimeEs(schedMs)} · ${offer.estimatedDurationMinutes} min · $payLabel",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isSubmitting,
                    border = BorderStroke(1.5.dp, ProCrimson),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ProCrimson),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .testTag("pro_offer_reject_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("RECHAZAR", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onAccept,
                    enabled = !isSubmitting && remainingSec > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProEmerald,
                        contentColor = ProObsidian
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(60.dp)
                        .testTag("pro_offer_accept_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = ProObsidian)
                    } else {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ACEPTAR", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
