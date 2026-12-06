package com.mauridev.mauribarberpro.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mauridev.mauribarberpro.data.model.BarberProfile
import com.mauridev.mauribarberpro.data.model.BarberRegistrationDraft
import com.mauridev.mauribarberpro.data.model.ServiceItem
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import com.mauridev.mauribarberpro.ui.theme.ProAmber
import com.mauridev.mauribarberpro.ui.theme.ProCrimson
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceDark
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated

private val DIAL_CODES = listOf("+34", "+351", "+33", "+39", "+44", "+49", "+52", "+57", "+1")

@Composable
fun ProAuthScreen(
    dialCode: String,
    isSendingSms: Boolean,
    isVerifyingOtp: Boolean,
    isGoogleSigningIn: Boolean,
    verificationId: String?,
    errorMessage: String?,
    onDialCodeChange: (String) -> Unit,
    onSendSms: (Activity, String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onResetOtp: () -> Unit,
    onGoogleSignIn: (Activity) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var phoneDigits by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF101522), ProObsidian, Color(0xFF07090D))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = ProGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, ProGold.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = null,
                                tint = ProGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "MAURI BARBER PRO · ESPAÑA",
                                style = MaterialTheme.typography.labelMedium,
                                color = ProGold
                            )
                        }
                    }

                    Text(
                        text = "Acceso para barberos profesionales",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Gestiona tu disponibilidad en vivo, acepta servicios cercanos y controla tus ingresos desde tu móvil.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.PhoneAndroid,
                                contentDescription = null,
                                tint = ProGold
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (verificationId == null) {
                                    "Verifica tu teléfono por SMS"
                                } else {
                                    "Introduce el código SMS"
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        if (verificationId == null) {
                            Button(
                                onClick = { if (activity != null) onGoogleSignIn(activity) },
                                enabled = !isGoogleSigningIn && !isSendingSms && !isVerifyingOtp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("pro_google_signin_primary_button")
                            ) {
                                if (isGoogleSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = ProObsidian
                                    )
                                } else {
                                    Text("Continuar con Google", fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            Text(
                                text = "O accede con tu teléfono por SMS",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DIAL_CODES) { code ->
                                    FilterChip(
                                        selected = dialCode == code,
                                        onClick = { onDialCodeChange(code) },
                                        label = { Text(code) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phoneDigits,
                                onValueChange = { phoneDigits = it.filter { c -> c.isDigit() || c == ' ' }.take(15) },
                                label = { Text("Número de móvil ($dialCode)") },
                                placeholder = { Text("612 345 678") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pro_phone_input")
                            )

                            Button(
                                onClick = {
                                    val e164 = ProDomainLogic.buildE164Phone(dialCode, phoneDigits)
                                    if (activity != null) onSendSms(activity, e164)
                                },
                                enabled = !isSendingSms && ProDomainLogic.isValidE164Phone(
                                    ProDomainLogic.buildE164Phone(dialCode, phoneDigits)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("pro_send_sms_button")
                            ) {
                                if (isSendingSms) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = ProObsidian
                                    )
                                } else {
                                    Icon(Icons.Filled.Sms, contentDescription = null)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Enviar código SMS")
                                }
                            }
                        } else {
                            Text(
                                text = "Hemos enviado un código de 6 dígitos al teléfono ${ProDomainLogic.buildE164Phone(dialCode, phoneDigits)}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                                label = { Text("Código de verificación (6 dígitos)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pro_otp_input")
                            )
                            Button(
                                onClick = { onVerifyOtp(otpCode) },
                                enabled = !isVerifyingOtp && ProDomainLogic.isValidOtpCode(otpCode),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("pro_verify_otp_button")
                            ) {
                                if (isVerifyingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = ProObsidian
                                    )
                                } else {
                                    Text("Verificar y entrar")
                                }
                            }
                            TextButton(
                                onClick = {
                                    otpCode = ""
                                    onResetOtp()
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Cambiar número")
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = errorMessage,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (activity != null &&
                                        (errorMessage.contains("17006") ||
                                            errorMessage.contains("reCAPTCHA", ignoreCase = true) ||
                                            errorMessage.contains("Google", ignoreCase = true))
                                    ) {
                                        Button(
                                            onClick = { onGoogleSignIn(activity) },
                                            enabled = !isGoogleSigningIn && !isSendingSms && !isVerifyingOtp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("pro_error_google_fallback_button")
                                        ) {
                                            Text("Entrar ahora con Google")
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        OutlinedButton(
                            onClick = { if (activity != null) onGoogleSignIn(activity) },
                            enabled = !isGoogleSigningIn && !isSendingSms && !isVerifyingOtp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("pro_google_signin_button")
                        ) {
                            if (isGoogleSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Continuar con Google")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Todas las cuentas profesionales requieren validación administrativa antes de activar el GPS y recibir solicitudes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProRegistrationScreen(
    initialDraft: BarberRegistrationDraft,
    servicesCatalog: List<ServiceItem>,
    isSubmitting: Boolean,
    isUploadingPhoto: Boolean,
    errorMessage: String?,
    onUploadAvatar: (Uri, (String) -> Unit) -> Unit,
    onUploadPortfolio: (Uri, (String) -> Unit) -> Unit,
    onUploadVerificationDoc: (Uri, () -> Unit) -> Unit,
    onSubmitRegistration: (BarberRegistrationDraft) -> Unit,
    onSignOut: () -> Unit
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }
    var verificationDocUploaded by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadAvatar(uri) { url -> draft = draft.copy(photoUrl = url) }
        }
    }

    val portfolioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadPortfolio(uri) { url ->
                draft = draft.copy(portfolioUrls = (draft.portfolioUrls + url).distinct().take(12))
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadVerificationDoc(uri) {
                verificationDocUploaded = true
            }
        }
    }

    val canSubmit = draft.fullName.trim().length >= 2 &&
        draft.city.trim().length >= 2 &&
        draft.workZone.trim().length >= 2 &&
        (draft.offersHome || draft.offersShop) &&
        draft.selectedServiceIds.isNotEmpty() &&
        !isSubmitting &&
        !isUploadingPhoto

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alta Profesional",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ProGold
                    )
                    Text(
                        text = "Completa tu perfil para la verificación administrativa en España.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onSignOut) {
                    Icon(Icons.Filled.Logout, contentDescription = "Cerrar sesión", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Salir")
                }
            }
        }

        // Photo & Identity
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("1. Identidad profesional", style = MaterialTheme.typography.titleMedium, color = ProGold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(ProSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!draft.photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = draft.photoUrl,
                                    contentDescription = "Foto del barbero",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Filled.Badge, contentDescription = null, tint = ProGold, modifier = Modifier.size(32.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isUploadingPhoto,
                            modifier = Modifier.testTag("pro_pick_avatar_button")
                        ) {
                            Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (draft.photoUrl == null) "Subir fotografía" else "Cambiar foto")
                        }
                    }

                    OutlinedTextField(
                        value = draft.fullName,
                        onValueChange = { draft = draft.copy(fullName = it) },
                        label = { Text("Nombre y apellidos *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pro_reg_fullname")
                    )
                    OutlinedTextField(
                        value = draft.businessName,
                        onValueChange = { draft = draft.copy(businessName = it) },
                        label = { Text("Nombre comercial o marca") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.bio,
                        onValueChange = { draft = draft.copy(bio = it.take(500)) },
                        label = { Text("Descripción profesional y especialidades") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.yearsExperience,
                        onValueChange = { draft = draft.copy(yearsExperience = it.filter(Char::isDigit).take(2)) },
                        label = { Text("Años de experiencia") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Zone, Radius & Modality
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("2. Zona, radio y modalidad", style = MaterialTheme.typography.titleMedium, color = ProGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = draft.city,
                            onValueChange = { draft = draft.copy(city = it) },
                            label = { Text("Ciudad *") },
                            leadingIcon = { Icon(Icons.Filled.LocationCity, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = draft.workZone,
                            onValueChange = { draft = draft.copy(workZone = it) },
                            label = { Text("Zona de trabajo *") },
                            placeholder = { Text("Ej. Chamberí") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Radio de desplazamiento: ${draft.maxRadiusKm} km",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = draft.maxRadiusKm.toFloat(),
                        onValueChange = { draft = draft.copy(maxRadiusKm = it.toInt().coerceIn(1, 50)) },
                        valueRange = 1f..50f
                    )

                    Text("Modalidad de servicio *", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = draft.offersHome,
                            onClick = { draft = draft.copy(offersHome = !draft.offersHome) },
                            label = { Text("A domicilio") }
                        )
                        FilterChip(
                            selected = draft.offersShop,
                            onClick = { draft = draft.copy(offersShop = !draft.offersShop) },
                            label = { Text("En local") }
                        )
                    }
                }
            }
        }

        // Services, Prices & Durations
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("3. Servicios, precios (EUR) y duración", style = MaterialTheme.typography.titleMedium, color = ProGold)
                    val catalogOrFallback = remember(servicesCatalog) {
                        if (servicesCatalog.isNotEmpty()) servicesCatalog
                        else listOf(
                            ServiceItem("svc_fade", "Degradado / Fade", "HAIRCUT", null, 40, 2200),
                            ServiceItem("svc_classic", "Corte clásico", "HAIRCUT", null, 30, 1800),
                            ServiceItem("svc_beard", "Arreglo de barba a navaja", "BEARD", null, 25, 1400),
                            ServiceItem("svc_combo", "Combo Corte + Barba", "COMBO", null, 60, 3200)
                        )
                    }

                    catalogOrFallback.forEach { svc ->
                        val selected = svc.id in draft.selectedServiceIds
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(ProSurfaceElevated)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { checked ->
                                        val next = if (checked) draft.selectedServiceIds + svc.id
                                        else draft.selectedServiceIds - svc.id
                                        draft = draft.copy(selectedServiceIds = next)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(svc.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Tarifa base: ${ProDomainLogic.formatEuro(svc.basePriceCents)} · ${svc.durationMinutes} min",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (selected) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = draft.customPricesEuros[svc.id]
                                            ?: "%.2f".format(svc.basePriceCents / 100.0),
                                        onValueChange = { v ->
                                            draft = draft.copy(
                                                customPricesEuros = draft.customPricesEuros + (svc.id to v)
                                            )
                                        },
                                        label = { Text("Precio (€)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = draft.customDurationsMin[svc.id]
                                            ?: svc.durationMinutes.toString(),
                                        onValueChange = { v ->
                                            draft = draft.copy(
                                                customDurationsMin = draft.customDurationsMin + (svc.id to v.filter(Char::isDigit))
                                            )
                                        },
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
        }

        // Portfolio & Administrative Verification
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("4. Portfolio y verificación administrativa", style = MaterialTheme.typography.titleMedium, color = ProGold)

                    OutlinedButton(
                        onClick = {
                            portfolioPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploadingPhoto,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Añadir foto de trabajo (${draft.portfolioUrls.size}/12)")
                    }

                    if (draft.portfolioUrls.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(draft.portfolioUrls) { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = "Trabajo realizado",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(MaterialTheme.shapes.small)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draft.verificationNote,
                        onValueChange = { draft = draft.copy(verificationNote = it.take(400)) },
                        label = { Text("Datos para verificación (autónomo / titulaciones)") },
                        placeholder = { Text("Ej. Alta RETA España, experiencia en barbería tradicional") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            docPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploadingPhoto,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            if (verificationDocUploaded) Icons.Filled.CheckCircle else Icons.Filled.UploadFile,
                            contentDescription = null,
                            tint = if (verificationDocUploaded) ProEmerald else ProGold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (verificationDocUploaded) "Documento de verificación subido"
                            else "Adjuntar documento de verificación (privado)"
                        )
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            Button(
                onClick = { onSubmitRegistration(draft) },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("pro_submit_registration_button")
            ) {
                if (isSubmitting || isUploadingPhoto) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = ProObsidian
                    )
                } else {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Enviar solicitud de verificación")
                }
            }
        }
    }
}

@Composable
fun ProApprovalGateScreen(
    barberProfile: BarberProfile,
    onEditProfile: () -> Unit,
    onOpenSupport: () -> Unit,
    onSignOut: () -> Unit
) {
    val (icon, accent, title, description) = when (barberProfile.approvalStatus) {
        "REJECTED" -> Quadruple(
            Icons.Filled.GppBad,
            ProCrimson,
            "Solicitud profesional rechazada",
            "El equipo de verificación ha revisado tu perfil y necesita correcciones antes de habilitar tus servicios. Actualiza tus datos o contacta con soporte."
        )
        "SUSPENDED" -> Quadruple(
            Icons.Filled.GppBad,
            ProCrimson,
            "Cuenta profesional suspendida",
            "Tu cuenta se encuentra temporalmente suspendida y no puede recibir solicitudes ni publicar ubicación GPS. Contacta con atención al profesional."
        )
        else -> Quadruple(
            Icons.Filled.HourglassTop,
            ProAmber,
            "Cuenta pendiente de aprobación",
            "Hemos recibido tu perfil profesional. Por seguridad de los clientes, un barbero en estado PENDING no puede activarse en el mapa ni recibir solicitudes hasta ser aprobado por administración."
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ProObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = ProSurfaceDark),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(38.dp))
                }

                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = barberProfile.approvalStatus,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = barberProfile.businessName?.ifBlank { barberProfile.displayName } ?: barberProfile.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${barberProfile.city ?: "España"} · Radio ${barberProfile.maxRadiusKm.toInt()} km · ${barberProfile.serviceIds.size} servicios",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onEditProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("pro_gate_edit_profile")
                ) {
                    Text("Revisar o completar mi perfil")
                }

                OutlinedButton(
                    onClick = onOpenSupport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Filled.SupportAgent, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Contactar con soporte")
                }

                TextButton(
                    onClick = onSignOut,
                    colors = ButtonDefaults.textButtonColors(contentColor = ProCrimson)
                ) {
                    Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cerrar sesión")
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
