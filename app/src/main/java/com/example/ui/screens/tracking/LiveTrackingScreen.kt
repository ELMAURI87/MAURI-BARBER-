package com.example.ui.screens.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingPrivateAddress
import com.example.core.model.BookingStatus
import com.example.core.model.LiveBarberLocation
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentStatus
import com.example.core.model.ServiceMode
import com.example.ui.components.BarberAvatar
import com.example.ui.components.BookingStatusPill
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.MapPinItem
import com.example.ui.components.MapPinKind
import com.example.ui.components.MauriBarberMapView
import com.example.ui.components.ObsidianCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.RatingStarsRow
import com.example.ui.components.ScreenTopBar
import com.example.ui.components.formatTimestampEs
import com.example.ui.screens.auth.mauriTextFieldColors
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperContainer
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper
import kotlinx.coroutines.delay

@Composable
fun LiveTrackingScreen(
    booking: Booking?,
    privateAddress: BookingPrivateAddress?,
    assignedBarber: BarberProfile?,
    liveBarberLocation: LiveBarberLocation?,
    allServices: List<BarberService>,
    staleMaxAgeSeconds: Long,
    isCancelBusy: Boolean,
    onBack: () -> Unit,
    onCancelBooking: (String, String) -> Unit,
    onExpireOffer: (String) -> Unit,
    onOpenBarberProfile: (String) -> Unit
) {
    var showCancelDialog by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            ScreenTopBar(
                title = stringResource(R.string.tracking_title),
                subtitle = booking?.let { "Reserva #${it.id.take(8).uppercase()}" },
                onBack = onBack
            )

            if (booking == null) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    EditorialEmptyStateCard(
                        title = "Reserva no encontrada",
                        body = "Estamos sincronizando la reserva desde Firestore o ya no existe.",
                        actionLabel = "Volver",
                        onAction = onBack
                    )
                }
                return
            }

            val status = BookingStatus.fromRaw(booking.status)
            val paymentStatus = PaymentStatus.fromRaw(booking.paymentStatus)
            val destLat = privateAddress?.exactLat?.takeIf { it != 0.0 } ?: booking.approximateLat
            val destLng = privateAddress?.exactLng?.takeIf { it != 0.0 } ?: booking.approximateLng

            val freshBarberLoc = liveBarberLocation?.takeIf {
                MauriBarberDomainLogic.isGpsFresh(it.updatedAtMs, nowMs, staleMaxAgeSeconds)
            }
            val gpsAvailable = freshBarberLoc != null && status.isTrackable()
            val liveDistanceKm = if (freshBarberLoc != null && destLat != 0.0 && destLng != 0.0) {
                MauriBarberDomainLogic.computeHaversineKm(
                    freshBarberLoc.lat,
                    freshBarberLoc.lng,
                    destLat,
                    destLng
                )
            } else null

            val pins = buildList {
                if (destLat != 0.0 && destLng != 0.0) {
                    add(
                        MapPinItem(
                            id = "dest",
                            title = if (booking.serviceMode == ServiceMode.SHOP.name) "Barbería" else "Tu dirección",
                            subtitle = booking.publicAreaLabel,
                            lat = destLat,
                            lng = destLng,
                            kind = if (booking.serviceMode == ServiceMode.SHOP.name) MapPinKind.SHOP else MapPinKind.CUSTOMER
                        )
                    )
                }
                if (freshBarberLoc != null) {
                    add(
                        MapPinItem(
                            id = "barber_live",
                            title = assignedBarber?.displayName ?: "Tu barbero",
                            subtitle = liveDistanceKm?.let { "A ${MauriBarberDomainLogic.formatDistanceKm(it)}" } ?: "",
                            lat = freshBarberLoc.lat,
                            lng = freshBarberLoc.lng,
                            kind = MapPinKind.BARBER
                        )
                    )
                }
            }
            val routePoints = if (freshBarberLoc != null && destLat != 0.0 && destLng != 0.0) {
                listOf(freshBarberLoc.lat to freshBarberLoc.lng, destLat to destLng)
            } else emptyList()

            val serviceNames = allServices
                .filter { it.id in booking.serviceIds }
                .map { it.name }

            val offerRemainingSeconds = booking.offerExpiresAt?.let {
                ((it.toDate().time - nowMs) / 1000L).coerceAtLeast(0L)
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live Map Card
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(18.dp))
                    ) {
                        MauriBarberMapView(
                            centerLat = freshBarberLoc?.lat ?: destLat,
                            centerLng = freshBarberLoc?.lng ?: destLng,
                            pins = pins,
                            routePoints = routePoints,
                            zoomLevel = 14f,
                            showOfflineBadge = true,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                            BookingStatusPill(status = status)
                        }
                        if (liveDistanceKm != null) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, BurnishedGold)
                            ) {
                                Text(
                                    text = MauriBarberDomainLogic.formatDistanceKm(liveDistanceKm),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ChampagneGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Honest GPS unavailable banner whenever tracking lacks fresh real RTDB coordinates
                if (status.isTrackable() && !gpsAvailable) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CopperContainer,
                            border = BorderStroke(1.dp, WarmCopper.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tracking_gps_unavailable_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GpsOff,
                                    contentDescription = null,
                                    tint = CopperHighlight
                                )
                                Text(
                                    text = stringResource(R.string.tracking_gps_unavailable),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Offer timeout banner while searching / offered
                if (status == BookingStatus.OFFERED || status == BookingStatus.SEARCHING || status == BookingStatus.REQUESTED) {
                    item {
                        ObsidianCard(copperBorder = true) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.HourglassTop, contentDescription = null, tint = ChampagneGold)
                                    Text(
                                        text = when (status) {
                                            BookingStatus.OFFERED -> "Esperando respuesta del barbero"
                                            else -> "Buscando profesional disponible…"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ChampagneGold
                                    )
                                }
                                Text(
                                    text = "Si el profesional rechaza o no responde a tiempo, la oferta pasa automáticamente al siguiente barbero cercano.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (status == BookingStatus.OFFERED && offerRemainingSeconds != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (offerRemainingSeconds > 0L) "Expira en ${offerRemainingSeconds}s" else "Oferta expirada",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (offerRemainingSeconds == 0L) WarmCopper else ChampagneGold
                                        )
                                        if (offerRemainingSeconds == 0L) {
                                            TextButton(onClick = { onExpireOffer(booking.id) }) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = BurnishedGold)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reasignar", color = BurnishedGold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Assigned barber card
                if (assignedBarber != null) {
                    item {
                        ObsidianCard(
                            copperBorder = true,
                            onClick = { onOpenBarberProfile(assignedBarber.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BarberAvatar(
                                    photoUrl = assignedBarber.photoUrl,
                                    displayName = assignedBarber.displayName,
                                    size = 56.dp,
                                    onlineDot = gpsAvailable || assignedBarber.online
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Tu barbero asignado", style = MaterialTheme.typography.labelSmall, color = WarmCopper)
                                    Text(assignedBarber.displayName, style = MaterialTheme.typography.titleMedium)
                                    RatingStarsRow(rating = assignedBarber.ratingAvg, count = assignedBarber.ratingCount)
                                }
                                Text("Ver perfil", style = MaterialTheme.typography.labelMedium, color = BurnishedGold)
                            }
                        }
                    }
                }

                // Cash payment summary
                item {
                    ObsidianCard(copperBorder = paymentStatus == PaymentStatus.PAID) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Payments,
                                        contentDescription = null,
                                        tint = BurnishedGold
                                    )
                                    Text(
                                        text = PaymentMethod.CASH.labelEs,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                PaymentStatusPill(status = paymentStatus)
                            }

                            Text(
                                text = MauriBarberDomainLogic.formatEuros(booking.totalCents),
                                style = MaterialTheme.typography.headlineSmall,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )

                            if (paymentStatus == PaymentStatus.PAID) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Cobro en efectivo confirmado por el barbero.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldOnline
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.payment_cash_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberPending,
                                    modifier = Modifier.testTag("tracking_cash_pending_note")
                                )
                            }
                        }
                    }
                }

                // Vertical 7-step progress timeline
                item {
                    ObsidianCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Estado de tu reserva", style = MaterialTheme.typography.titleMedium)
                            val activeStep = MauriBarberDomainLogic.trackingStepIndex(status)
                            val steps = listOf(
                                "Reserva solicitada / buscando",
                                "Oferta enviada a barbero",
                                "Barbero confirmado",
                                "Barbero en camino",
                                "Barbero ha llegado",
                                "Servicio en curso",
                                "Servicio completado"
                            )
                            if (status == BookingStatus.CANCELLED || status == BookingStatus.EXPIRED) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CrimsonContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = status.labelEs,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = CrimsonError
                                        )
                                        if (!booking.cancellationReason.isNullOrBlank()) {
                                            Text(
                                                text = "Motivo: ${booking.cancellationReason}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            } else {
                                steps.forEachIndexed { idx, label ->
                                    val done = idx <= activeStep
                                    val current = idx == activeStep
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        current -> BurnishedGold
                                                        done -> EmeraldContainer
                                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (done && !current) {
                                                Icon(
                                                    Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = EmeraldOnline,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                current -> ChampagneGold
                                                done -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Booking details & private address summary
                item {
                    ObsidianCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Detalles de la cita", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Modalidad: ${ServiceMode.fromRaw(booking.serviceMode).labelEs}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Fecha: ${formatTimestampEs(booking.scheduledAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (serviceNames.isNotEmpty()) {
                                Text(
                                    text = "Servicios: ${serviceNames.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            HorizontalDivider(color = HairlineSlate, modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = WarmCopper, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (privateAddress != null) {
                                        buildString {
                                            append(privateAddress.exactAddress)
                                            if (!privateAddress.floorDoor.isNullOrBlank()) append(", ${privateAddress.floorDoor}")
                                            append(" · ${privateAddress.postalCode} ${privateAddress.city}")
                                            if (!privateAddress.accessNotes.isNullOrBlank()) append("\nNotas: ${privateAddress.accessNotes}")
                                        }
                                    } else {
                                        booking.publicAreaLabel.ifBlank { "Dirección privada protegida" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Cancel button if active
                if (MauriBarberDomainLogic.canCancelBooking(booking)) {
                    item {
                        OutlinedButton(
                            onClick = { showCancelDialog = true },
                            enabled = !isCancelBusy,
                            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("tracking_cancel_button")
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCancelBusy) "Cancelando…" else stringResource(R.string.tracking_cancel_booking),
                                color = CrimsonError
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }

            if (showCancelDialog) {
                CancelBookingReasonDialog(
                    onDismiss = { showCancelDialog = false },
                    onConfirm = { reason ->
                        showCancelDialog = false
                        onCancelBooking(booking.id, reason)
                    }
                )
            }
        }
    }
}

@Composable
fun CancelBookingReasonDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Cancelar reserva") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Indícanos brevemente el motivo de cancelación.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(240) },
                    label = { Text("Motivo (mín. 3 caracteres)") },
                    placeholder = { Text("Cambio de planes") },
                    modifier = Modifier.fillMaxWidth().testTag("cancel_reason_input"),
                    colors = mauriTextFieldColors()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = reason.trim().length >= 3,
                onClick = { onConfirm(reason.trim()) },
                modifier = Modifier.testTag("confirm_cancel_booking_button")
            ) {
                Text("Confirmar cancelación", color = CrimsonError)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Volver") }
        }
    )
}
