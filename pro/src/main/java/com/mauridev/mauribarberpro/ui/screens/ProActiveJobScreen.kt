package com.mauridev.mauribarberpro.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mauridev.mauribarberpro.data.model.BookingPrivateAddress
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.data.model.CustomerLiveCoord
import com.mauridev.mauribarberpro.data.model.LocationTelemetryState
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.components.ProMapView
import com.mauridev.mauribarberpro.ui.theme.ProCopper
import com.mauridev.mauribarberpro.ui.theme.ProCrimson
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated

@Composable
fun ProActiveJobScreen(
    booking: BookingRecord,
    privateAddress: BookingPrivateAddress?,
    customerLiveCoord: CustomerLiveCoord?,
    telemetry: LocationTelemetryState,
    isBusy: Boolean,
    onBack: () -> Unit,
    onMarkEnRoute: (String) -> Unit,
    onMarkArrived: (String) -> Unit,
    onStartService: (String) -> Unit,
    onCompleteBooking: (String, Boolean) -> Unit,
    onCancelBooking: (String, String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showCompleteDialog by remember { mutableStateOf(false) }
    var cashCollectedChecked by remember { mutableStateOf(true) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }

    val destLat = customerLiveCoord?.lat ?: privateAddress?.exactLat?.takeIf { it != 0.0 } ?: booking.approximateLat
    val destLng = customerLiveCoord?.lng ?: privateAddress?.exactLng?.takeIf { it != 0.0 } ?: booking.approximateLng
    val distKm = if (telemetry.lat != null && telemetry.lng != null) {
        ProDomainLogic.haversineKm(telemetry.lat, telemetry.lng, destLat, destLng)
    } else null
    val etaMin = distKm?.let { ProDomainLogic.estimateDrivingMinutes(it) }

    val steps = listOf(
        "accepted" to "Aceptada",
        "barber_en_route" to "En camino",
        "arrived" to "Llegado",
        "in_service" to "En servicio",
        "completed" to "Finalizado"
    )
    val currentStepIndex = steps.indexOfFirst { it.first == booking.status }.coerceAtLeast(0)

    Box(modifier = Modifier.fillMaxSize()) {
        // Fullscreen route map
        ProMapView(
            barberLat = telemetry.lat,
            barberLng = telemetry.lng,
            isAvailable = false,
            radiusKm = 2.0,
            destinationLat = destLat,
            destinationLng = destLng,
            destinationLabel = privateAddress?.exactAddress?.ifBlank { booking.publicAreaLabel } ?: booking.publicAreaLabel,
            showRouteLine = true,
            modifier = Modifier.fillMaxSize()
        )

        // Top Bar overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.testTag("pro_active_job_back")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver al radar")
            }

            Surface(
                color = ProSurfaceDark.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ProGold)
            ) {
                Text(
                    text = buildString {
                        append(ProDomainLogic.bookingStatusLabelEs(booking.status))
                        if (distKm != null && etaMin != null) {
                            append(" · %.1f km (~%d min)".format(distKm, etaMin))
                        }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ProGold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom Active Job Control Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ProSurfaceDark.copy(alpha = 0.98f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 5-Step Service Progress Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    steps.forEachIndexed { idx, (_, label) ->
                        val active = idx <= currentStepIndex
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(
                                        color = if (active) ProGold else ProSurfaceElevated,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (idx == currentStepIndex) ProGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Service & Payment Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = booking.serviceNamesSnapshot.joinToString(" + ").ifBlank { "Servicio reservado" },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${booking.estimatedDurationMinutes} min · ${if (booking.paymentMethod == "CASH") "Cobro en efectivo" else "Pago online confirmado"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = ProDomainLogic.formatEuro(booking.totalCents),
                        style = MaterialTheme.typography.headlineSmall,
                        color = ProEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Post-acceptance exact customer address card (GDPR private/address)
                Surface(
                    color = ProSurfaceElevated,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = ProCopper, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = privateAddress?.let { addr ->
                                    buildString {
                                        append(addr.exactAddress)
                                        if (!addr.floorDoor.isNullOrBlank()) append(", ${addr.floorDoor}")
                                        append(" · ${addr.postalCode} ${addr.city}")
                                    }
                                } ?: "${booking.publicAreaLabel} (cargando dirección exacta...)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!privateAddress?.accessNotes.isNullOrBlank()) {
                            Text(
                                text = "Notas de acceso: ${privateAddress?.accessNotes}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!booking.customerNotes.isNullOrBlank()) {
                            Text(
                                text = "Nota del cliente: ${booking.customerNotes}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Navigation & Phone Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val navUri = Uri.parse("google.navigation:q=$destLat,$destLng&mode=d")
                            val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
                                setPackage("com.google.android.apps.maps")
                            }
                            runCatching {
                                context.startActivity(navIntent)
                            }.onFailure {
                                val fallback = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("geo:$destLat,$destLng?q=$destLat,$destLng")
                                )
                                runCatching { context.startActivity(fallback) }
                            }
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(52.dp)
                            .testTag("pro_open_google_maps_button")
                    ) {
                        Icon(Icons.Filled.Navigation, contentDescription = null, tint = ProGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Google Maps")
                    }

                    if (!privateAddress?.customerPhone.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${privateAddress?.customerPhone}"))
                                runCatching { context.startActivity(dial) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, tint = ProEmerald)
                            Spacer(Modifier.width(6.dp))
                            Text("Llamar")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Giant Primary 5-Step Transition CTA
                when (booking.status) {
                    "accepted" -> {
                        Button(
                            onClick = { onMarkEnRoute(booking.id) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ProGold, contentColor = ProObsidian),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .testTag("pro_mark_en_route_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = ProObsidian)
                            else {
                                Icon(Icons.Filled.DirectionsCar, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Text("EN CAMINO AL CLIENTE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    "barber_en_route" -> {
                        Button(
                            onClick = { onMarkArrived(booking.id) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ProGold, contentColor = ProObsidian),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .testTag("pro_mark_arrived_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = ProObsidian)
                            else {
                                Icon(Icons.Filled.Flag, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Text("HE LLEGADO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    "arrived" -> {
                        Button(
                            onClick = { onStartService(booking.id) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ProEmerald, contentColor = ProObsidian),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .testTag("pro_start_service_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = ProObsidian)
                            else {
                                Icon(Icons.Filled.ContentCut, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Text("INICIAR SERVICIO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    "in_service" -> {
                        Button(
                            onClick = { showCompleteDialog = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ProEmerald, contentColor = ProObsidian),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .testTag("pro_complete_service_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = ProObsidian)
                            else {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Text("FINALIZAR SERVICIO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                if (booking.status in setOf("accepted", "barber_en_route", "arrived")) {
                    TextButton(
                        onClick = { showCancelDialog = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = ProCrimson),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancelar reserva por incidencia")
                    }
                }
            }
        }
    }

    if (showCompleteDialog) {
        val isCash = booking.paymentMethod == "CASH"
        AlertDialog(
            onDismissRequest = { showCompleteDialog = false },
            title = { Text("Confirmar finalización") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Importe total del servicio: ${ProDomainLogic.formatEuro(booking.totalCents)}. Tu neto confirmado será ${ProDomainLogic.formatEuro(booking.barberNetCents)}."
                    )
                    if (isCash) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = cashCollectedChecked,
                                onCheckedChange = { cashCollectedChecked = it }
                            )
                            Text("Confirmo haber cobrado ${ProDomainLogic.formatEuro(booking.totalCents)} en efectivo al cliente.")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCompleteDialog = false
                        onCompleteBooking(booking.id, if (isCash) cashCollectedChecked else false)
                    },
                    enabled = !isCash || cashCollectedChecked
                ) {
                    Text("Finalizar y registrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompleteDialog = false }) {
                    Text("Volver")
                }
            }
        )
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancelar servicio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Indica el motivo de la cancelación. Se notificará al cliente al instante.")
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it.take(200) },
                        label = { Text("Motivo de cancelación") },
                        singleLine = false,
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelDialog = false
                        onCancelBooking(booking.id, cancelReason.trim().ifBlank { "Incidencia profesional" })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ProCrimson, contentColor = Color.White),
                    enabled = cancelReason.trim().length >= 4
                ) {
                    Text("Confirmar cancelación")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Volver")
                }
            }
        )
    }
}
