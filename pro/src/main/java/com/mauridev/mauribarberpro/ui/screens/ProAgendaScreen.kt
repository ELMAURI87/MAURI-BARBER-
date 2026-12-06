package com.mauridev.mauribarberpro.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.BlockedTimeSlot
import com.mauridev.mauribarberpro.data.model.BookingRecord
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.theme.ProAmber
import com.mauridev.mauribarberpro.ui.theme.ProCrimson
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProAgendaScreen(
    barberProfile: BarberProfile,
    bookings: List<BookingRecord>,
    blockedSlots: List<BlockedTimeSlot>,
    onOpenBooking: (BookingRecord) -> Unit,
    onAddBlockedSlot: (Long, Long, String) -> Unit,
    onDeleteBlockedSlot: (String) -> Unit,
    onSaveWeeklySchedule: (Map<String, String>) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var blockOverlapError by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val startOfToday = remember(now) {
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val endOfToday = startOfToday + 24L * 3600_000L

    val todayBookings = remember(bookings, startOfToday, endOfToday) {
        bookings.filter { b ->
            val ts = b.scheduledAt?.toDate()?.time ?: 0L
            b.status !in setOf("cancelled", "expired") && ts in startOfToday..endOfToday
        }.sortedBy { it.scheduledAt?.seconds ?: 0L }
    }
    val upcomingBookings = remember(bookings, endOfToday) {
        bookings.filter { b ->
            val ts = b.scheduledAt?.toDate()?.time ?: 0L
            b.status in setOf("accepted", "barber_en_route", "arrived", "in_service", "offered") && ts > endOfToday
        }.sortedBy { it.scheduledAt?.seconds ?: 0L }
    }
    val historyBookings = remember(bookings) {
        bookings.filter { it.status == "completed" }
    }
    val cancelledBookings = remember(bookings) {
        bookings.filter { it.status in setOf("cancelled", "expired") }
    }

    val displayed = when (selectedTab) {
        0 -> todayBookings
        1 -> upcomingBookings
        2 -> historyBookings
        else -> cancelledBookings
    }

    val tabs = listOf(
        "Hoy (${todayBookings.size})",
        "Próximas (${upcomingBookings.size})",
        "Historial",
        "Canceladas"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Agenda Profesional", style = MaterialTheme.typography.headlineMedium, color = ProGold)
                Text(
                    "Prevención automática de solapamientos activa",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = { showScheduleDialog = true },
                modifier = Modifier.testTag("pro_edit_schedule_button")
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Horario")
            }
        }

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = ProSurfaceDark
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Blocked Time Slots Management Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Block, contentDescription = null, tint = ProAmber, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Bloqueos de horario (${blockedSlots.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            Button(
                                onClick = {
                                    blockOverlapError = null
                                    showBlockDialog = true
                                },
                                modifier = Modifier.testTag("pro_add_blocked_slot_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Bloquear")
                            }
                        }

                        if (blockedSlots.isEmpty()) {
                            Text(
                                "Sin bloqueos activos. Bloquea pausas o citas privadas para evitar solapamientos en el despacho.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            blockedSlots.forEach { slot ->
                                val sMs = slot.startAt?.toDate()?.time ?: 0L
                                val eMs = slot.endAt?.toDate()?.time ?: 0L
                                Surface(
                                    color = ProSurfaceElevated,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(slot.reason, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${ProDomainLogic.formatDateTimeEs(sMs)} → ${ProDomainLogic.formatTimeEs(eMs)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDeleteBlockedSlot(slot.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Eliminar bloqueo", tint = ProCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (displayed.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = ProGold, modifier = Modifier.size(36.dp))
                            Text("No hay reservas en esta vista", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Las citas aceptadas y completadas aparecerán sincronizadas aquí en tiempo real.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayed, key = { it.id }) { booking ->
                    AgendaBookingCard(
                        booking = booking,
                        onClick = { onOpenBooking(booking) }
                    )
                }
            }
        }
    }

    if (showBlockDialog) {
        var hoursAhead by remember { mutableIntStateOf(1) }
        var durationHours by remember { mutableIntStateOf(2) }
        var reason by remember { mutableStateOf("Descanso / cita personal") }

        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Bloquear franja horaria") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Inicio del bloqueo:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "En 1h", 3 to "En 3h", 24 to "Mañana").forEach { (h, label) ->
                            FilterChip(
                                selected = hoursAhead == h,
                                onClick = { hoursAhead = h },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("Duración:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "1 h", 2 to "2 h", 4 to "4 h").forEach { (d, label) ->
                            FilterChip(
                                selected = durationHours == d,
                                onClick = { durationHours = d },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(120) },
                        label = { Text("Motivo del bloqueo") },
                        singleLine = true
                    )
                    if (blockOverlapError != null) {
                        Text(
                            text = blockOverlapError!!,
                            color = ProCrimson,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val startMs = System.currentTimeMillis() + hoursAhead * 3600_000L
                    val endMs = startMs + durationHours * 3600_000L
                    val activeWindows = bookings
                        .filter { it.status in ProDomainLogic.ACTIVE_JOB_STATUSES }
                        .mapNotNull { b ->
                            val s = b.scheduledAt?.toDate()?.time ?: return@mapNotNull null
                            s to (s + b.estimatedDurationMinutes * 60_000L)
                        } + blockedSlots.mapNotNull { sl ->
                        val s = sl.startAt?.toDate()?.time ?: return@mapNotNull null
                        val e = sl.endAt?.toDate()?.time ?: return@mapNotNull null
                        s to e
                    }

                    if (ProDomainLogic.hasScheduleOverlap(startMs, endMs, activeWindows, turnaroundBufferMinutes = 0)) {
                        blockOverlapError = "Esta franja se solapa con una reserva activa o bloqueo existente."
                    } else {
                        showBlockDialog = false
                        onAddBlockedSlot(startMs, endMs, reason)
                    }
                }) {
                    Text("Guardar bloqueo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showScheduleDialog) {
        val days = listOf(
            "mon" to "Lunes",
            "tue" to "Martes",
            "wed" to "Miércoles",
            "thu" to "Jueves",
            "fri" to "Viernes",
            "sat" to "Sábado",
            "sun" to "Domingo"
        )
        var scheduleMap by remember(barberProfile.weeklySchedule) {
            mutableStateOf(
                days.associate { (k, _) ->
                    k to (barberProfile.weeklySchedule[k] ?: if (k == "sun") "Cerrado" else "09:00-20:00")
                }
            )
        }
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Disponibilidad horaria semanal") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(days) { (key, label) ->
                        OutlinedTextField(
                            value = scheduleMap[key].orEmpty(),
                            onValueChange = { scheduleMap = scheduleMap + (key to it.take(24)) },
                            label = { Text(label) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showScheduleDialog = false
                    onSaveWeeklySchedule(scheduleMap)
                }) {
                    Text("Guardar horario")
                }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun AgendaBookingCard(
    booking: BookingRecord,
    onClick: () -> Unit
) {
    val badgeColor = when (booking.status) {
        "completed" -> ProEmerald
        "cancelled", "expired" -> ProCrimson
        else -> ProGold
    }
    val schedMs = booking.scheduledAt?.toDate()?.time ?: 0L

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
        border = BorderStroke(1.dp, if (booking.status in ProDomainLogic.ACTIVE_JOB_STATUSES) ProGold else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = ProDomainLogic.bookingStatusLabelEs(booking.status),
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = ProDomainLogic.formatEuro(booking.totalCents),
                    style = MaterialTheme.typography.titleMedium,
                    color = ProEmerald,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = booking.serviceNamesSnapshot.joinToString(" + ").ifBlank { "Servicio Mauri Barber" },
                style = MaterialTheme.typography.titleMedium
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.EventAvailable, contentDescription = null, tint = ProGold, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${ProDomainLogic.formatDateTimeEs(schedMs)} · ${booking.estimatedDurationMinutes} min · ${booking.publicAreaLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
