package com.example.ui.screens.profile

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.location.LocationHelper
import com.example.core.model.FavoriteBarber
import com.example.core.model.SavedAddress
import com.example.core.model.SupportTicket
import com.example.core.model.UserNotification
import com.example.core.model.UserProfile
import com.example.ui.components.BarberAvatar
import com.example.ui.components.EditorialEmptyStateCard
import com.example.ui.components.ObsidianCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.components.formatTimestampEs
import com.example.ui.screens.auth.mauriTextFieldColors
import com.example.ui.theme.AntiqueGoldContainer
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CopperHighlight
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.WarmCopper
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    profile: UserProfile?,
    favoritesCount: Int,
    addressesCount: Int,
    unreadNotifsCount: Int,
    openTicketsCount: Int,
    isBusy: Boolean,
    onUpdateProfile: (displayName: String, phoneE164: String?) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenAddresses: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenLegal: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            ScreenTopBar(
                title = "Mi perfil",
                subtitle = "Cuenta, direcciones y privacidad"
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ObsidianCard(copperBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            BarberAvatar(
                                photoUrl = profile?.photoUrl,
                                displayName = profile?.displayName ?: "Cliente",
                                size = 64.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.displayName?.ifBlank { "Cliente Mauri Barber" } ?: "Cliente",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = profile?.phoneNumber ?: "Sin teléfono añadido",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (profile?.phoneVerified == true) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Teléfono verificado",
                                            tint = EmeraldOnline,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("profile_edit_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Editar perfil", tint = BurnishedGold)
                            }
                        }
                    }
                }

                item {
                    ProfileMenuRow(
                        icon = Icons.Filled.Favorite,
                        title = "Barberos favoritos",
                        subtitle = "$favoritesCount guardado(s)",
                        testTag = "profile_favorites_row",
                        onClick = onOpenFavorites
                    )
                }
                item {
                    ProfileMenuRow(
                        icon = Icons.Filled.LocationOn,
                        title = "Direcciones guardadas",
                        subtitle = "$addressesCount dirección(es)",
                        testTag = "profile_addresses_row",
                        onClick = onOpenAddresses
                    )
                }
                item {
                    ProfileMenuRow(
                        icon = Icons.Filled.Notifications,
                        title = "Notificaciones",
                        subtitle = if (unreadNotifsCount > 0) "$unreadNotifsCount sin leer" else "Al día",
                        badgeCount = unreadNotifsCount,
                        testTag = "profile_notifications_row",
                        onClick = onOpenNotifications
                    )
                }
                item {
                    ProfileMenuRow(
                        icon = Icons.Filled.SupportAgent,
                        title = "Soporte e incidencias",
                        subtitle = if (openTicketsCount > 0) "$openTicketsCount abierta(s)" else "Abrir una consulta",
                        testTag = "profile_support_row",
                        onClick = onOpenSupport
                    )
                }
                item {
                    ProfileMenuRow(
                        icon = Icons.Filled.Gavel,
                        title = "Privacidad y condiciones (RGPD)",
                        subtitle = "Información legal · España",
                        testTag = "profile_legal_row",
                        onClick = onOpenLegal
                    )
                }

                item { Spacer(modifier = Modifier.height(10.dp)) }

                item {
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, HairlineSlate),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_sign_out), color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_delete_account_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = CrimsonError)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_delete_account), color = CrimsonError)
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showEditDialog && profile != null) {
        EditProfileDialog(
            initialName = profile.displayName,
            initialPhone = profile.phoneNumber ?: "",
            onDismiss = { showEditDialog = false },
            onSave = { name, phone ->
                showEditDialog = false
                onUpdateProfile(name, phone)
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("¿Eliminar tu cuenta?", color = CrimsonError) },
            text = {
                Text(
                    text = stringResource(R.string.delete_account_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Eliminar definitivamente", color = CrimsonError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeCount: Int = 0,
    testTag: String,
    onClick: () -> Unit
) {
    ObsidianCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badgeCount > 0) {
                Surface(shape = RoundedCornerShape(999.dp), color = BurnishedGold) {
                    Text(
                        text = "$badgeCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnGoldDark,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditProfileDialog(
    initialName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    val validPhone = phone.isBlank() || Regex("^\\+[1-9][0-9]{6,14}$").matches(phone.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Editar perfil") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Nombre y apellidos") },
                    singleLine = true,
                    colors = mauriTextFieldColors()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' }.take(16) },
                    label = { Text("Teléfono (formato +34...)") },
                    placeholder = { Text("+34612345678") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = mauriTextFieldColors()
                )
                if (!validPhone) {
                    Text(
                        text = "Usa formato internacional E.164, por ejemplo +34612345678.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmCopper
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().length in 2..80 && validPhone,
                onClick = { onSave(name.trim(), phone.trim().takeIf { it.isNotEmpty() }) }
            ) {
                Text("Guardar", color = BurnishedGold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun FavoritesScreen(
    favorites: List<FavoriteBarber>,
    onBack: () -> Unit,
    onOpenBarber: (String) -> Unit,
    onRemoveFavorite: (String, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        ScreenTopBar(title = "Favoritos", subtitle = "Tus barberos de confianza", onBack = onBack)
        if (favorites.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                EditorialEmptyStateCard(
                    title = "Sin favoritos aún",
                    body = "Pulsa el icono del corazón en cualquier barbero para guardarlo aquí.",
                    showIllustration = false
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(favorites, key = { it.id }) { fav ->
                    val bId = fav.barberId.ifBlank { fav.id }
                    ObsidianCard(onClick = { onOpenBarber(bId) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BarberAvatar(photoUrl = fav.photoUrl, displayName = fav.displayName, size = 48.dp)
                            Text(fav.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveFavorite(bId, fav.displayName) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Quitar favorito", tint = WarmCopper)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SavedAddressesScreen(
    addresses: List<SavedAddress>,
    onBack: () -> Unit,
    onSaveAddress: (
        addressId: String?,
        label: String,
        exactAddress: String,
        floorDoor: String?,
        postalCode: String,
        city: String,
        latitude: Double,
        longitude: Double,
        accessNotes: String?,
        primary: Boolean
    ) -> Unit,
    onDeleteAddress: (String) -> Unit
) {
    var editingAddress by remember { mutableStateOf<SavedAddress?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianVoid,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAddress = null
                    showEditor = true
                },
                containerColor = BurnishedGold,
                contentColor = OnGoldDark,
                modifier = Modifier.testTag("add_address_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Añadir dirección")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ScreenTopBar(title = "Direcciones guardadas", onBack = onBack)
            if (addresses.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    EditorialEmptyStateCard(
                        title = "Sin direcciones guardadas",
                        body = "Guarda tu casa o trabajo para reservar cortes a domicilio en segundos.",
                        showIllustration = false,
                        actionLabel = "Añadir dirección",
                        onAction = { showEditor = true }
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(addresses, key = { it.id }) { addr ->
                        ObsidianCard(
                            copperBorder = addr.primary,
                            onClick = {
                                editingAddress = addr
                                showEditor = true
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = BurnishedGold)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(addr.label, style = MaterialTheme.typography.titleSmall)
                                        if (addr.primary) {
                                            Text("Principal", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(addr.exactAddress)
                                            if (!addr.floorDoor.isNullOrBlank()) append(", ${addr.floorDoor}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${addr.postalCode} ${addr.city}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteAddress(addr.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Eliminar dirección", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AddressEditorDialog(
            initial = editingAddress,
            onDismiss = { showEditor = false },
            onSave = { label, exact, floor, cp, city, lat, lng, notes, primary ->
                showEditor = false
                onSaveAddress(editingAddress?.id, label, exact, floor, cp, city, lat, lng, notes, primary)
            }
        )
    }
}

@Composable
private fun AddressEditorDialog(
    initial: SavedAddress?,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String, String, Double, Double, String?, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf(initial?.label ?: "Casa") }
    var exact by remember { mutableStateOf(initial?.exactAddress ?: "") }
    var floor by remember { mutableStateOf(initial?.floorDoor ?: "") }
    var cp by remember { mutableStateOf(initial?.postalCode ?: "") }
    var city by remember { mutableStateOf(initial?.city ?: "") }
    var notes by remember { mutableStateOf(initial?.accessNotes ?: "") }
    var primary by remember { mutableStateOf(initial?.primary ?: true) }
    var lat by remember { mutableDoubleStateOf(initial?.latitude ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LAT) }
    var lng by remember { mutableDoubleStateOf(initial?.longitude ?: MauriBarberDomainLogic.DEFAULT_SPAIN_LNG) }

    val fillGps: () -> Unit = {
        scope.launch {
            val coords = LocationHelper.fetchCurrentLocation(context)
            if (coords != null) {
                lat = coords.first
                lng = coords.second
                val resolved = LocationHelper.reverseGeocode(context, lat, lng)
                if (resolved != null) {
                    if (resolved.exactAddress.isNotBlank()) exact = resolved.exactAddress
                    if (resolved.postalCode.isNotBlank()) cp = resolved.postalCode
                    if (resolved.city.isNotBlank()) city = resolved.city
                }
            }
        }
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            res[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) fillGps()
    }

    val canSave = label.trim().length in 2..40 &&
        exact.trim().length >= 5 &&
        MauriBarberDomainLogic.isValidSpanishPostalCode(cp) &&
        city.trim().length >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (initial == null) "Nueva dirección" else "Editar dirección") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) fillGps()
                        else permLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                    border = BorderStroke(1.dp, BurnishedGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rellenar con mi GPS", color = ChampagneGold)
                }
                OutlinedTextField(value = label, onValueChange = { label = it.take(40) }, label = { Text("Etiqueta (Casa, Oficina…)") }, singleLine = true, colors = mauriTextFieldColors())
                OutlinedTextField(value = exact, onValueChange = { exact = it.take(200) }, label = { Text("Calle y número") }, singleLine = true, colors = mauriTextFieldColors())
                OutlinedTextField(value = floor, onValueChange = { floor = it.take(40) }, label = { Text("Piso / Puerta") }, singleLine = true, colors = mauriTextFieldColors())
                OutlinedTextField(
                    value = cp,
                    onValueChange = { cp = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("Código postal (5 dígitos)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = mauriTextFieldColors()
                )
                OutlinedTextField(value = city, onValueChange = { city = it.take(80) }, label = { Text("Ciudad") }, singleLine = true, colors = mauriTextFieldColors())
                OutlinedTextField(value = notes, onValueChange = { notes = it.take(300) }, label = { Text("Notas de acceso") }, maxLines = 2, colors = mauriTextFieldColors())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dirección principal", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = primary,
                        onCheckedChange = { primary = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = OnGoldDark, checkedTrackColor = BurnishedGold)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        label.trim(),
                        exact.trim(),
                        floor.trim().takeIf { it.isNotEmpty() },
                        cp.trim(),
                        city.trim(),
                        lat,
                        lng,
                        notes.trim().takeIf { it.isNotEmpty() },
                        primary
                    )
                }
            ) {
                Text("Guardar", color = BurnishedGold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun NotificationsScreen(
    notifications: List<UserNotification>,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenBooking: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        ScreenTopBar(title = "Notificaciones", onBack = onBack)
        if (notifications.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                EditorialEmptyStateCard(
                    title = "Sin notificaciones",
                    body = "Aquí recibirás avisos cuando un barbero acepte, salga en camino, llegue o se confirme tu pago.",
                    showIllustration = false
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications, key = { it.id }) { item ->
                    ObsidianCard(
                        copperBorder = !item.read,
                        onClick = {
                            if (!item.read) onMarkRead(item.id)
                            item.bookingId?.takeIf { it.isNotBlank() }?.let(onOpenBooking)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (!item.read) ChampagneGold else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatTimestampEs(item.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CopperHighlight
                                )
                            }
                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SupportScreen(
    tickets: List<SupportTicket>,
    supportEmail: String?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreateTicket: (category: String, subject: String, description: String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianVoid,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = BurnishedGold,
                contentColor = OnGoldDark,
                modifier = Modifier.testTag("create_ticket_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Nueva incidencia")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ScreenTopBar(
                title = "Soporte e incidencias",
                subtitle = supportEmail ?: "soporte@mauribarber.es",
                onBack = onBack
            )
            if (tickets.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    EditorialEmptyStateCard(
                        title = "No has abierto incidencias",
                        body = "Si necesitas ayuda con una reserva o pago, crea un ticket y nuestro equipo en España lo revisará.",
                        showIllustration = false,
                        actionLabel = "Crear ticket",
                        onAction = { showCreate = true }
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tickets, key = { it.id }) { ticket ->
                        ObsidianCard(copperBorder = ticket.status == "OPEN") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(ticket.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(
                                        text = ticket.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ticket.status == "RESOLVED") EmeraldOnline else ChampagneGold
                                    )
                                }
                                Text(ticket.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatTimestampEs(ticket.createdAt), style = MaterialTheme.typography.labelSmall, color = CopperHighlight)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var category by remember { mutableStateOf("BOOKING") }
        var subject by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        val categories = listOf(
            "BOOKING" to "Reserva",
            "PAYMENT" to "Pago",
            "SAFETY" to "Seguridad",
            "ACCOUNT" to "Cuenta",
            "OTHER" to "Otro"
        )
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Nueva incidencia") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.take(3).forEach { (code, label) ->
                            FilterChip(
                                selected = category == code,
                                onClick = { category = code },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AntiqueGoldContainer,
                                    selectedLabelColor = ChampagneGold
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it.take(140) },
                        label = { Text("Asunto") },
                        singleLine = true,
                        colors = mauriTextFieldColors()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it.take(2000) },
                        label = { Text("Descripción (mín. 10 caracteres)") },
                        maxLines = 4,
                        colors = mauriTextFieldColors()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isBusy && subject.trim().length >= 3 && desc.trim().length >= 10,
                    onClick = {
                        showCreate = false
                        onCreateTicket(category, subject.trim(), desc.trim())
                    }
                ) {
                    Text("Enviar", color = BurnishedGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
fun LegalScreen(
    supportEmail: String?,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        ScreenTopBar(title = "Privacidad y condiciones", subtitle = "RGPD · LOPDGDD España", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LegalSection(
                title = "1. Responsable del tratamiento",
                body = "MAURI BARBER (España). Contacto de privacidad y soporte: ${supportEmail ?: "soporte@mauribarber.es"}."
            )
            LegalSection(
                title = "2. Datos tratados y minimización",
                body = "Únicamente recogemos tu nombre, número de teléfono, direcciones guardadas voluntariamente, historial de reservas, valoraciones y tokens técnicos de notificación push."
            )
            LegalSection(
                title = "3. Protección de dirección y ubicación",
                body = "Tu dirección exacta se almacena en una subcolección privada inaccesible al público y solo se muestra al barbero aprobado que haya aceptado tu reserva. Nunca rastreamos tu ubicación en segundo plano."
            )
            LegalSection(
                title = "4. Pagos en efectivo",
                body = "Los servicios se abonan en efectivo (EUR) directamente al profesional al finalizar la cita. El importe queda registrado como pendiente hasta que el barbero confirma el cobro."
            )
            LegalSection(
                title = "5. Derechos ARCO-POL y supresión (Art. 17 RGPD)",
                body = "Puedes acceder, rectificar o eliminar tu cuenta y datos personales directamente desde Perfil → Eliminar mi cuenta. Las cuentas con reservas activas deben completarlas o cancelarlas antes de la eliminación."
            )
            LegalSection(
                title = "6. Condiciones del servicio",
                body = "Los precios mostrados proceden en tiempo real del servidor en EUR. Solo operan barberos previamente aprobados por administración. Puedes cancelar una reserva activa indicando el motivo desde la pantalla de seguimiento o historial."
            )
        }
    }
}

@Composable
private fun LegalSection(title: String, body: String) {
    ObsidianCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = ChampagneGold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
