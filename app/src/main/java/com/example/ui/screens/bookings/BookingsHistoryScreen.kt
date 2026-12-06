package com.example.ui.screens.bookings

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.model.BarberProfile
import com.example.core.model.BarberService
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentStatus
import com.example.core.model.ServiceMode
import com.example.ui.components.BookingStatusPill
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.InteractiveStarSelector
import com.example.ui.components.ObsidianCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.ScreenTopBar
import com.example.ui.components.formatTimestampEs
import com.example.ui.screens.auth.mauriTextFieldColors
import com.example.ui.screens.tracking.CancelBookingReasonDialog
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingsHistoryScreen(
    activeBookings: List<Booking>,
    historyBookings: List<Booking>,
    services: List<BarberService>,
    barbers: List<BarberProfile>,
    reviewedBookingIds: Set<String>,
    busyAction: String?,
    onOpenTracking: (String) -> Unit,
    onCancelBooking: (String, String) -> Unit,
    onSubmitReview: (bookingId: String, barberId: String, rating: Int, comment: String?) -> Unit,
    onStartNewBooking: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var bookingToCancel by remember { mutableStateOf<Booking?>(null) }
    var bookingToReview by remember { mutableStateOf<Booking?>(null) }

    val serviceById = remember(services) { services.associateBy { it.id } }
    val barberById = remember(barbers) { barbers.associateBy { it.id } }
    val shownList = if (selectedTab == 0) activeBookings else historyBookings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            ScreenTopBar(
                title = "Mis reservas",
                subtitle = "Seguimiento en tiempo real e historial"
            )

            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianVoid,
                contentColor = ChampagneGold
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Activas (${activeBookings.size})") },
                    modifier = Modifier.testTag("bookings_tab_active")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Historial (${historyBookings.size})") },
                    modifier = Modifier.testTag("bookings_tab_history")
                )
            }

            if (shownList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialEmptyStateCard(
                        title = if (selectedTab == 0) "No tienes reservas activas" else "Tu historial está vacío",
                        body = if (selectedTab == 0) {
                            "Solicita un corte a domicilio o reserva cita en una barbería cercana."
                        } else {
                            "Aquí aparecerán tus citas completadas, canceladas o expiradas."
                        },
                        actionLabel = if (selectedTab == 0) "Nueva reserva" else null,
                        onAction = if (selectedTab == 0) onStartNewBooking else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("bookings_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shownList, key = { it.id }) { booking ->
                        val status = BookingStatus.fromRaw(booking.status)
                        val payStatus = PaymentStatus.fromRaw(booking.paymentStatus)
                        val payMethod = PaymentMethod.fromRaw(booking.paymentMethod)
                        val barberName = booking.barberId?.let { barberById[it]?.displayName }
                        val serviceSummary = booking.serviceIds.mapNotNull { serviceById[it]?.name }
                            .joinToString(" · ")
                            .ifBlank { "${booking.serviceIds.size} servicio(s)" }
                        val canReview = MauriBarberDomainLogic.canReviewBooking(booking, reviewedBookingIds)
                        val alreadyReviewed = booking.id in reviewedBookingIds

                        ObsidianCard(
                            copperBorder = status.isActive(),
                            onClick = { onOpenTracking(booking.id) },
                            modifier = Modifier.fillMaxWidth().testTag("booking_card_${booking.id}")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BookingStatusPill(status = status)
                                    PaymentStatusPill(status = payStatus)
                                }

                                Text(
                                    text = serviceSummary,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = WarmCopper, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "${formatTimestampEs(booking.scheduledAt)} · ${ServiceMode.fromRaw(booking.serviceMode).labelEs}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (booking.publicAreaLabel.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = WarmCopper, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = booking.publicAreaLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (!barberName.isNullOrBlank()) {
                                    Text(
                                        text = "Barbero: $barberName",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ChampagneGold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${MauriBarberDomainLogic.formatEuros(booking.totalCents)} · ${payMethod.labelEs}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ChampagneGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (alreadyReviewed) {
                                        Text(
                                            text = "Valorada ✓",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldOnline
                                        )
                                    }
                                }

                                if (status.isActive()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GoldPrimaryButton(
                                            text = "Seguir en vivo",
                                            onClick = { onOpenTracking(booking.id) },
                                            modifier = Modifier.weight(1.3f)
                                        )
                                        OutlinedButton(
                                            onClick = { bookingToCancel = booking },
                                            enabled = busyAction != "cancel_${booking.id}",
                                            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.6f)),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f).height(52.dp)
                                        ) {
                                            Text("Cancelar", color = CrimsonError)
                                        }
                                    }
                                } else if (canReview) {
                                    OutlinedButton(
                                        onClick = { bookingToReview = booking },
                                        border = BorderStroke(1.dp, HairlineCopper),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("leave_review_button_${booking.id}")
                                    ) {
                                        Icon(Icons.Filled.RateReview, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Dejar valoración verificada", color = ChampagneGold)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }

    bookingToCancel?.let { target ->
        CancelBookingReasonDialog(
            onDismiss = { bookingToCancel = null },
            onConfirm = { reason ->
                bookingToCancel = null
                onCancelBooking(target.id, reason)
            }
        )
    }

    bookingToReview?.let { target ->
        VerifiedReviewDialog(
            isSubmitting = busyAction == "review_${target.id}",
            onDismiss = { bookingToReview = null },
            onSubmit = { rating, comment ->
                val bId = target.barberId ?: return@VerifiedReviewDialog
                onSubmitReview(target.id, bId, rating, comment)
                bookingToReview = null
            }
        )
    }
}

@Composable
private fun VerifiedReviewDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Int, String?) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Valorar servicio") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Tu valoración verificada ayuda a otros clientes de Mauri Barber.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                InteractiveStarSelector(
                    rating = rating,
                    onRatingChange = { rating = it }
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(600) },
                    label = { Text("Comentario (opcional)") },
                    placeholder = { Text("Puntualidad, acabado, trato…") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("review_comment_input"),
                    colors = mauriTextFieldColors()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = { onSubmit(rating, comment.trim().takeIf { it.isNotEmpty() }) },
                modifier = Modifier.testTag("submit_review_button")
            ) {
                Text("Publicar", color = BurnishedGold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
