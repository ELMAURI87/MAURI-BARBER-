package com.mauridev.mauribarberpro.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.NotificationRecord
import com.mauridev.mauribarberpro.data.model.ProSubScreen
import com.mauridev.mauribarberpro.data.model.ReviewRecord
import com.mauridev.mauribarberpro.data.model.ServiceItem
import com.mauridev.mauribarberpro.data.model.SupportTicketRecord
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.theme.ProAmber
import com.mauridev.mauribarberpro.ui.theme.ProCrimson
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated

@Composable
fun ProProfileScreen(
    barberProfile: BarberProfile,
    unreadNotificationsCount: Int,
    reviewsCount: Int,
    onUpdateRadiusKm: (Int) -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onNavigateSubScreen: (ProSubScreen) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    var radiusDraft by remember(barberProfile.maxRadiusKm) {
        mutableIntStateOf(barberProfile.maxRadiusKm.toInt().coerceIn(1, 50))
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, ProGold.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(ProSurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!barberProfile.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = barberProfile.photoUrl,
                                contentDescription = "Foto profesional",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Filled.Badge, contentDescription = null, tint = ProGold, modifier = Modifier.size(34.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = barberProfile.businessName?.ifBlank { barberProfile.displayName } ?: barberProfile.displayName,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${barberProfile.displayName} · ${barberProfile.city ?: "España"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = ProEmerald.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = ProDomainLogic.approvalStatusLabelEs(barberProfile.approvalStatus),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ProEmerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "★ %.1f (%d)".format(barberProfile.ratingAvg, barberProfile.ratingCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = ProGold
                            )
                        }
                    }
                }
            }
        }

        // Radius & Temporary Pause Controls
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
                        Text("Radio de desplazamiento", style = MaterialTheme.typography.titleMedium)
                        Text("$radiusDraft km", style = MaterialTheme.typography.titleMedium, color = ProGold)
                    }
                    Slider(
                        value = radiusDraft.toFloat(),
                        onValueChange = { radiusDraft = it.toInt().coerceIn(1, 50) },
                        onValueChangeFinished = { onUpdateRadiusKm(radiusDraft) },
                        valueRange = 1f..50f
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pausar disponibilidad temporalmente", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Detiene nuevas ofertas sin cerrar tu jornada",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = barberProfile.availabilityPaused,
                            onCheckedChange = onTogglePause
                        )
                    }
                }
            }
        }

        // Professional Management Menu
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column {
                    ProfileMenuRow(
                        icon = Icons.Filled.Edit,
                        title = "Editar perfil profesional",
                        subtitle = "Nombre comercial, ciudad, zona, biografía y foto",
                        onClick = { onNavigateSubScreen(ProSubScreen.ProfileEdit) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.PhotoLibrary,
                        title = "Galería de trabajos",
                        subtitle = "${barberProfile.portfolioUrls.size} fotografías publicadas",
                        onClick = { onNavigateSubScreen(ProSubScreen.PortfolioGallery) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.ContentCut,
                        title = "Servicios, precios y duraciones",
                        subtitle = "${barberProfile.serviceIds.size} servicios activos",
                        onClick = { onNavigateSubScreen(ProSubScreen.ServicesPricing) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.Notifications,
                        title = "Notificaciones",
                        subtitle = if (unreadNotificationsCount > 0) "$unreadNotificationsCount sin leer" else "Todas leídas",
                        onClick = { onNavigateSubScreen(ProSubScreen.Notifications) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.Star,
                        title = "Valoraciones recibidas",
                        subtitle = "$reviewsCount reseñas verificadas de clientes",
                        onClick = { onNavigateSubScreen(ProSubScreen.Reviews) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.SupportAgent,
                        title = "Atención al profesional",
                        subtitle = "Incidencias, verificación y cobros",
                        onClick = { onNavigateSubScreen(ProSubScreen.Support) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileMenuRow(
                        icon = Icons.Filled.Gavel,
                        title = "Privacidad RGPD y uso de GPS",
                        subtitle = "Transparencia de ubicación y protección de datos",
                        onClick = { onNavigateSubScreen(ProSubScreen.Legal) }
                    )
                }
            }
        }

        // Sign Out & Account Deletion
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("pro_sign_out_button")
                ) {
                    Icon(Icons.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Cerrar sesión")
                }

                TextButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = ProCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_delete_account_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Eliminar cuenta profesional (RGPD)")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar cuenta profesional") },
            text = {
                Text(
                    "Esta acción eliminará tu perfil profesional, desconectará tu GPS y ejecutará la baja definitiva conforme al RGPD. No se puede deshacer."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ProCrimson, contentColor = Color.White)
                ) {
                    Text("Eliminar definitivamente")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ProGold, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProPortfolioScreen(
    portfolioUrls: List<String>,
    isUploading: Boolean,
    onUploadPhoto: (Uri) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onUploadPhoto(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
    ) {
        TopAppBar(
            title = { Text("Galería de trabajos") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Button(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !isUploading && portfolioUrls.size < 12,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isUploading) "Subiendo foto..." else "Subir fotografía (${portfolioUrls.size}/12)")
            }

            if (portfolioUrls.isEmpty()) {
                Text(
                    "Sube fotografías reales de tus cortes y degradados para aumentar la conversión en la app de clientes.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(portfolioUrls) { url ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .background(ProSurfaceElevated)
                        ) {
                            AsyncImage(
                                model = url,
                                contentDescription = "Trabajo profesional",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { onRemovePhoto(url) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(CircleShape)
                                    .background(ProObsidian.copy(alpha = 0.78f))
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Eliminar foto", tint = ProCrimson)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProServicesPricingScreen(
    barberProfile: BarberProfile,
    servicesCatalog: List<ServiceItem>,
    onSaveServices: (List<String>, Map<String, Long>, Map<String, Long>, List<String>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val catalog = remember(servicesCatalog) {
        if (servicesCatalog.isNotEmpty()) servicesCatalog
        else listOf(
            ServiceItem("svc_fade", "Degradado / Fade", "HAIRCUT", null, 40, 2200),
            ServiceItem("svc_classic", "Corte clásico", "HAIRCUT", null, 30, 1800),
            ServiceItem("svc_beard", "Arreglo de barba", "BEARD", null, 25, 1400),
            ServiceItem("svc_combo", "Combo Corte + Barba", "COMBO", null, 60, 3200)
        )
    }

    var selectedIds by remember(barberProfile.serviceIds) { mutableStateOf(barberProfile.serviceIds.toSet()) }
    var offersHome by remember(barberProfile.serviceModes) { mutableStateOf("HOME" in barberProfile.serviceModes) }
    var offersShop by remember(barberProfile.serviceModes) { mutableStateOf("SHOP" in barberProfile.serviceModes) }
    var pricesEur by remember(barberProfile.customServicePrices) {
        mutableStateOf(
            barberProfile.customServicePrices.mapValues { "%.2f".format(it.value / 100.0) }
        )
    }
    var durationsMin by remember(barberProfile.customServiceDurations) {
        mutableStateOf(
            barberProfile.customServiceDurations.mapValues { it.value.toString() }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
    ) {
        TopAppBar(
            title = { Text("Servicios y tarifas (EUR)") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = offersHome,
                        onClick = { offersHome = !offersHome },
                        label = { Text("A domicilio") }
                    )
                    FilterChip(
                        selected = offersShop,
                        onClick = { offersShop = !offersShop },
                        label = { Text("En local") }
                    )
                }
            }

            items(catalog, key = { it.id }) { svc ->
                val checked = svc.id in selectedIds
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, if (checked) ProGold else MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    selectedIds = if (c) selectedIds + svc.id else selectedIds - svc.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(svc.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Base: ${ProDomainLogic.formatEuro(svc.basePriceCents)} · ${svc.durationMinutes} min",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (checked) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = pricesEur[svc.id] ?: "%.2f".format(svc.basePriceCents / 100.0),
                                    onValueChange = { pricesEur = pricesEur + (svc.id to it) },
                                    label = { Text("Precio (€)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = durationsMin[svc.id] ?: svc.durationMinutes.toString(),
                                    onValueChange = { durationsMin = durationsMin + (svc.id to it.filter(Char::isDigit)) },
                                    label = { Text("Duración (min)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val modes = buildList {
                    if (offersHome) add("HOME")
                    if (offersShop) add("SHOP")
                }.ifEmpty { listOf("HOME") }
                val pricesMap = selectedIds.associateWith { id ->
                    val fallback = catalog.firstOrNull { it.id == id }?.basePriceCents?.toLong() ?: 2000L
                    val parsed = pricesEur[id]?.replace(",", ".")?.toDoubleOrNull()
                    if (parsed != null && parsed in 1.0..1000.0) (parsed * 100).toLong() else fallback
                }
                val durMap = selectedIds.associateWith { id ->
                    val fallback = catalog.firstOrNull { it.id == id }?.durationMinutes?.toLong() ?: 30L
                    durationsMin[id]?.toLongOrNull()?.coerceIn(5L, 240L) ?: fallback
                }
                onSaveServices(selectedIds.toList(), pricesMap, durMap, modes)
                onBack()
            },
            enabled = selectedIds.isNotEmpty() && (offersHome || offersShop),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(54.dp)
        ) {
            Text("Guardar servicios y tarifas")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProNotificationsScreen(
    notifications: List<NotificationRecord>,
    onMarkRead: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().background(ProObsidian)) {
        TopAppBar(
            title = { Text("Notificaciones") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notifications.isEmpty()) {
                item {
                    Text(
                        "No tienes notificaciones recientes.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(notifications, key = { it.id }) { item ->
                    Card(
                        onClick = { if (!item.read) onMarkRead(item.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.read) ProSurfaceDark else ProSurfaceElevated
                        ),
                        border = BorderStroke(1.dp, if (item.read) MaterialTheme.colorScheme.outline else ProGold)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(item.body, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                ProDomainLogic.formatDateTimeEs(item.createdAt?.toDate()?.time ?: 0L),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProReviewsScreen(
    ratingAvg: Double,
    reviews: List<ReviewRecord>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().background(ProObsidian)) {
        TopAppBar(
            title = { Text("Valoraciones (★ %.1f)".format(ratingAvg)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (reviews.isEmpty()) {
                item {
                    Text(
                        "Todavía no has recibido valoraciones de servicios completados.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(reviews, key = { it.id }) { rev ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("★".repeat(rev.rating.coerceIn(1, 5)), color = ProGold, style = MaterialTheme.typography.titleMedium)
                            if (!rev.comment.isNullOrBlank()) {
                                Text(rev.comment, style = MaterialTheme.typography.bodyLarge)
                            }
                            Text(
                                ProDomainLogic.formatDateTimeEs(rev.createdAt?.toDate()?.time ?: 0L),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProSupportScreen(
    tickets: List<SupportTicketRecord>,
    onCreateTicket: (String, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var category by remember { mutableStateOf("ACCOUNT") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(ProObsidian)) {
        TopAppBar(
            title = { Text("Atención al profesional") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Abrir consulta o incidencia", style = MaterialTheme.typography.titleMedium, color = ProGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ACCOUNT" to "Cuenta", "BOOKING" to "Reserva", "PAYMENT" to "Cobros").forEach { (k, lbl) ->
                                FilterChip(selected = category == k, onClick = { category = k }, label = { Text(lbl) })
                            }
                        }
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it.take(140) },
                            label = { Text("Asunto") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it.take(2000) },
                            label = { Text("Describe tu consulta (mín. 10 caracteres)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onCreateTicket(category, subject, description)
                                subject = ""
                                description = ""
                            },
                            enabled = subject.trim().length >= 3 && description.trim().length >= 10,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("Enviar ticket a soporte")
                        }
                    }
                }
            }

            items(tickets, key = { it.id }) { tk ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tk.subject, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(tk.status, style = MaterialTheme.typography.labelMedium, color = ProAmber)
                        }
                        Text(tk.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!tk.adminNotes.isNullOrBlank()) {
                            Text("Respuesta soporte: ${tk.adminNotes}", style = MaterialTheme.typography.bodyMedium, color = ProEmerald)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProLegalScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().background(ProObsidian)) {
        TopAppBar(
            title = { Text("Privacidad RGPD y GPS") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ProSurfaceDark)
        )
        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Seguimiento GPS transparente", style = MaterialTheme.typography.titleMedium, color = ProGold)
                        Text(
                            "El servicio en primer plano de MAURI BARBER PRO únicamente accede a tu ubicación cuando pulsas 'ESTOY DISPONIBLE' o durante un desplazamiento de un servicio aceptado. Al desconectarte se elimina tu posición pública en Realtime Database y se detiene el GPS inmediatamente.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text("Minimización de datos del cliente (RGPD)", style = MaterialTheme.typography.titleMedium, color = ProGold)
                        Text(
                            "Antes de aceptar una solicitud solo se muestra el barrio o zona aproximada. La dirección exacta únicamente es accesible tras aceptar la reserva y se revoca automáticamente al finalizar el servicio.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text("Pagos en efectivo y comisiones", style = MaterialTheme.typography.titleMedium, color = ProGold)
                        Text(
                            "Todos los servicios operan en modalidad de cobro directo en efectivo (EUR) al finalizar el corte, registrando automáticamente tu neto y la comisión de plataforma sin recopilar credenciales bancarias.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }
    }
}
