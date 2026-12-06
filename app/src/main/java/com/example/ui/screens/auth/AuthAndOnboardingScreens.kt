package com.example.ui.screens.auth

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.core.firebase.attemptAutoSignIn
import com.example.core.firebase.onGoogleSignInClicked
import com.example.core.firebase.signInWithPhoneCredential
import com.example.core.firebase.startPhoneNumberVerification
import com.example.core.firebase.verifyOtpAndSignIn
import com.example.core.location.LocationHelper
import com.example.core.model.CountryDialCode
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MauriBrandBadge
import com.example.ui.components.ObsidianCard
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneAuthScreen(
    initialDialCode: String = "+34",
    onDialCodeSaved: (String) -> Unit = {},
    onAuthenticated: () -> Unit = {},
    enableAutoSignIn: Boolean = true
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        try {
            CredentialManager.create(context)
        } catch (_: Exception) {
            null
        }
    }

    var selectedDial by rememberSaveable { mutableStateOf(initialDialCode.ifBlank { "+34" }) }
    val selectedCountry = remember(selectedDial) {
        MauriBarberDomainLogic.SUPPORTED_DIAL_CODES.firstOrNull { it.dialCode == selectedDial }
            ?: MauriBarberDomainLogic.DEFAULT_DIAL_CODE
    }
    var localPhone by rememberSaveable { mutableStateOf("") }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendSeconds by rememberSaveable { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showPrefixSheet by remember { mutableStateOf(false) }

    LaunchedEffect(enableAutoSignIn) {
        if (enableAutoSignIn && credentialManager != null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthenticated,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1_000L)
            resendSeconds -= 1
        }
    }

    val normalizedE164 = remember(selectedDial, localPhone) {
        MauriBarberDomainLogic.normalizePhoneToE164(selectedDial, localPhone)
    }
    val phoneValid = remember(selectedDial, localPhone) {
        MauriBarberDomainLogic.isValidPhoneForDialCode(selectedDial, localPhone)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        // Editorial dark luxury hero photo at top fading smoothly into obsidian void
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_auth_hero_1796501857299),
                contentDescription = stringResource(R.string.brand_wordmark),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianVoid.copy(alpha = 0.35f),
                                ObsidianVoid.copy(alpha = 0.65f),
                                ObsidianVoid
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
                MauriBrandBadge()
                Spacer(modifier = Modifier.height(118.dp))

                Text(
                    text = if (verificationId == null) {
                        stringResource(R.string.auth_title)
                    } else {
                        stringResource(R.string.auth_otp_title)
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (verificationId == null) {
                        stringResource(R.string.auth_subtitle)
                    } else {
                        stringResource(R.string.auth_otp_subtitle, normalizedE164)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                if (verificationId == null) {
                    // Instant Google Sign-In (pre-provisioned with verified SHA-1 in Firebase)
                    GoldPrimaryButton(
                        text = if (isGoogleLoading) "Conectando con Google…" else stringResource(R.string.action_sign_in_google),
                        enabled = !isLoading && !isGoogleLoading && credentialManager != null,
                        loading = isGoogleLoading,
                        testTag = "google_sign_in_primary_button",
                        onClick = {
                            val cm = credentialManager ?: return@GoldPrimaryButton
                            isGoogleLoading = true
                            errorMessage = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = cm,
                                onAuthSuccess = {
                                    isGoogleLoading = false
                                    onAuthenticated()
                                },
                                onAuthError = { msg ->
                                    isGoogleLoading = false
                                    errorMessage = msg
                                },
                                onAuthCancelled = {
                                    isGoogleLoading = false
                                },
                                scope = scope
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = HairlineSlate)
                        Text(
                            text = "O VERIFICA POR SMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = HairlineSlate)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Phone Entry Step (+34 default, international selector)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .height(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showPrefixSheet = true }
                                .testTag("country_prefix_selector"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, HairlineCopper)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = selectedCountry.flag, fontSize = 18.sp)
                                Text(
                                    text = selectedCountry.dialCode,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ChampagneGold,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.auth_prefix_title),
                                    tint = WarmCopper,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = localPhone,
                            onValueChange = { raw ->
                                localPhone = raw.filter { it.isDigit() || it == ' ' }.take(15)
                                errorMessage = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phone_number_input"),
                            label = { Text(stringResource(R.string.auth_phone_label)) },
                            placeholder = { Text(stringResource(R.string.auth_phone_placeholder)) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Phone,
                                    contentDescription = null,
                                    tint = BurnishedGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            colors = mauriTextFieldColors()
                        )
                    }

                    if (localPhone.isNotEmpty() && !phoneValid) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (selectedDial == "+34") {
                                "Introduce un número español válido de 9 dígitos (empieza por 6, 7, 8 o 9)."
                            } else {
                                "Introduce un número internacional válido."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmCopper
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    GoldPrimaryButton(
                        text = stringResource(R.string.auth_send_sms),
                        icon = Icons.Filled.Sms,
                        enabled = phoneValid && !isGoogleLoading,
                        loading = isLoading,
                        testTag = "send_sms_button",
                        onClick = {
                            if (activity == null) {
                                errorMessage = "No se encontró una actividad activa para enviar el SMS."
                                return@GoldPrimaryButton
                            }
                            isLoading = true
                            errorMessage = null
                            startPhoneNumberVerification(
                                activity = activity,
                                phoneNumberE164 = normalizedE164,
                                onCodeSent = { verId, token ->
                                    isLoading = false
                                    verificationId = verId
                                    resendToken = token
                                    resendSeconds = 60
                                },
                                onInstantVerified = { cred ->
                                    scope.launch {
                                        val res = signInWithPhoneCredential(cred)
                                        isLoading = false
                                        res.onSuccess { onAuthenticated() }
                                            .onFailure { e ->
                                                errorMessage = e.localizedMessage
                                                    ?: "Error al verificar el teléfono."
                                            }
                                    }
                                },
                                onVerificationFailed = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                }
                            )
                        }
                    )
                } else {
                    // 6-digit OTP Entry Step
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { raw ->
                            otpCode = raw.filter { it.isDigit() }.take(6)
                            errorMessage = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_code_input"),
                        label = { Text("Código de 6 dígitos") },
                        placeholder = { Text("123456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        colors = mauriTextFieldColors()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    GoldPrimaryButton(
                        text = stringResource(R.string.auth_verify_otp),
                        icon = Icons.Filled.VerifiedUser,
                        enabled = MauriBarberDomainLogic.isValidOtpCode(otpCode),
                        loading = isLoading,
                        testTag = "verify_otp_button",
                        onClick = {
                            val currentVerId = verificationId ?: return@GoldPrimaryButton
                            isLoading = true
                            errorMessage = null
                            scope.launch {
                                val res = verifyOtpAndSignIn(currentVerId, otpCode)
                                isLoading = false
                                res.onSuccess { onAuthenticated() }
                                    .onFailure {
                                        errorMessage = "Código SMS incorrecto o caducado. Inténtalo de nuevo."
                                    }
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                verificationId = null
                                otpCode = ""
                                errorMessage = null
                            },
                            modifier = Modifier.testTag("change_phone_button")
                        ) {
                            Text(
                                text = stringResource(R.string.auth_change_phone),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = resendSeconds == 0 && !isLoading && activity != null,
                            onClick = {
                                if (activity == null) return@TextButton
                                isLoading = true
                                errorMessage = null
                                startPhoneNumberVerification(
                                    activity = activity,
                                    phoneNumberE164 = normalizedE164,
                                    resendToken = resendToken,
                                    onCodeSent = { verId, token ->
                                        isLoading = false
                                        verificationId = verId
                                        resendToken = token
                                        resendSeconds = 60
                                    },
                                    onInstantVerified = { cred ->
                                        scope.launch {
                                            val res = signInWithPhoneCredential(cred)
                                            isLoading = false
                                            res.onSuccess { onAuthenticated() }
                                                .onFailure { e ->
                                                    errorMessage = e.localizedMessage
                                                }
                                        }
                                    },
                                    onVerificationFailed = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    }
                                )
                            },
                            modifier = Modifier.testTag("resend_otp_button")
                        ) {
                            Text(
                                text = if (resendSeconds > 0) {
                                    stringResource(R.string.auth_resend_countdown, resendSeconds)
                                } else {
                                    stringResource(R.string.auth_resend_otp)
                                },
                                color = if (resendSeconds == 0) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonContainer,
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("auth_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            if (credentialManager != null &&
                                (errorMessage!!.contains("17006") ||
                                    errorMessage!!.contains("reCAPTCHA", ignoreCase = true) ||
                                    errorMessage!!.contains("Google", ignoreCase = true))
                            ) {
                                GoldPrimaryButton(
                                    text = "Entrar ahora con Google",
                                    enabled = !isLoading && !isGoogleLoading,
                                    loading = isGoogleLoading,
                                    testTag = "error_google_fallback_button",
                                    onClick = {
                                        isGoogleLoading = true
                                        errorMessage = null
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isGoogleLoading = false
                                                onAuthenticated()
                                            },
                                            onAuthError = { msg ->
                                                isGoogleLoading = false
                                                errorMessage = msg
                                            },
                                            onAuthCancelled = {
                                                isGoogleLoading = false
                                            },
                                            scope = scope
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = HairlineSlate)
                    Text(
                        text = stringResource(R.string.auth_or_divider),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = HairlineSlate)
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = {
                        val cm = credentialManager ?: return@OutlinedButton
                        isGoogleLoading = true
                        errorMessage = null
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = cm,
                            onAuthSuccess = {
                                isGoogleLoading = false
                                onAuthenticated()
                            },
                            onAuthError = { msg ->
                                isGoogleLoading = false
                                errorMessage = msg
                            },
                            onAuthCancelled = {
                                isGoogleLoading = false
                            },
                            scope = scope
                        )
                    },
                    enabled = !isLoading && !isGoogleLoading && credentialManager != null,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineSlate),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("google_sign_in_button")
                ) {
                    Text(
                        text = if (isGoogleLoading) "Conectando…" else stringResource(R.string.action_sign_in_google),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.auth_google_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showPrefixSheet) {
        DialCodePickerSheet(
            selectedDialCode = selectedDial,
            onDismiss = { showPrefixSheet = false },
            onSelect = { country ->
                selectedDial = country.dialCode
                onDialCodeSaved(country.dialCode)
                showPrefixSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialCodePickerSheet(
    selectedDialCode: String,
    onDismiss: () -> Unit,
    onSelect: (CountryDialCode) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.auth_prefix_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.height(360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(MauriBarberDomainLogic.SUPPORTED_DIAL_CODES, key = { it.isoCode }) { country ->
                    val isSelected = country.dialCode == selectedDialCode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(country) }
                            .testTag("dial_code_${country.isoCode.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, if (isSelected) BurnishedGold else HairlineSlate)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(text = country.flag, fontSize = 20.sp)
                                Text(
                                    text = country.nameEs,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = country.dialCode,
                                style = MaterialTheme.typography.titleSmall,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileOnboardingScreen(
    initialDisplayName: String,
    verifiedPhoneNumber: String?,
    isSaving: Boolean,
    onSave: (displayName: String, phoneNumberE164: String?) -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by rememberSaveable { mutableStateOf(initialDisplayName) }
    var selectedDial by rememberSaveable { mutableStateOf("+34") }
    var localPhone by rememberSaveable {
        mutableStateOf(
            verifiedPhoneNumber?.removePrefix("+34") ?: ""
        )
    }
    var gdprAccepted by rememberSaveable { mutableStateOf(false) }
    var showLegalSheet by remember { mutableStateOf(false) }

    val phoneE164 = remember(verifiedPhoneNumber, selectedDial, localPhone) {
        verifiedPhoneNumber ?: localPhone.takeIf { it.isNotBlank() }?.let {
            MauriBarberDomainLogic.normalizePhoneToE164(selectedDial, it)
        }
    }
    val phoneOk = verifiedPhoneNumber != null ||
        localPhone.isBlank() ||
        MauriBarberDomainLogic.isValidPhoneForDialCode(selectedDial, localPhone)
    val canSubmit = displayName.trim().length in 2..80 && phoneOk && gdprAccepted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            MauriBrandBadge(compact = true)
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.onboarding_profile_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onboarding_profile_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(28.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(80) },
                modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input"),
                label = { Text(stringResource(R.string.onboarding_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                colors = mauriTextFieldColors()
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!verifiedPhoneNumber.isNullOrBlank()) {
                ObsidianCard(copperBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Teléfono verificado por SMS",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldOnline
                            )
                            Text(
                                text = verifiedPhoneNumber,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Verificado",
                            tint = EmeraldOnline
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = localPhone,
                    onValueChange = { localPhone = it.filter { c -> c.isDigit() }.take(12) },
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_phone_input"),
                    label = { Text("Teléfono de contacto (+34)") },
                    placeholder = { Text("612345678") },
                    prefix = { Text("+34 ", color = ChampagneGold) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    colors = mauriTextFieldColors()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Opcional con acceso Google. Se mostrará únicamente al barbero que acepte tu cita.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { gdprAccepted = !gdprAccepted }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = gdprAccepted,
                    onCheckedChange = { gdprAccepted = it },
                    modifier = Modifier.testTag("onboarding_gdpr_checkbox"),
                    colors = CheckboxDefaults.colors(
                        checkedColor = BurnishedGold,
                        checkmarkColor = ObsidianVoid
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onboarding_gdpr_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Leer resumen legal",
                        style = MaterialTheme.typography.labelMedium,
                        color = BurnishedGold,
                        modifier = Modifier.clickable { showLegalSheet = true }
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            GoldPrimaryButton(
                text = stringResource(R.string.onboarding_save_continue),
                enabled = canSubmit,
                loading = isSaving,
                testTag = "onboarding_save_button",
                onClick = { onSave(displayName.trim(), phoneE164) }
            )

            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(R.string.action_sign_out),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showLegalSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLegalSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Privacidad y Condiciones (RGPD · España)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChampagneGold
                )
                Text(
                    text = "MAURI BARBER trata tus datos conforme al Reglamento (UE) 2016/679 (RGPD) y la LOPDGDD (LO 3/2018). " +
                        "Recogemos únicamente tu nombre, teléfono, historial de reservas y dirección de servicio. " +
                        "Tu dirección exacta permanece cifrada y oculta en una subcolección privada y solo se revela al barbero que haya aceptado formalmente tu reserva. " +
                        "Nunca rastreamos tu ubicación en segundo plano. Puedes ejercer tus derechos de acceso, rectificación y supresión («Eliminar mi cuenta») en cualquier momento desde tu Perfil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun PermissionsOnboardingScreen(
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    var locationGranted by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            MauriBrandBadge(compact = true)
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.perm_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.perm_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(28.dp))

            PermissionCard(
                icon = Icons.Filled.LocationOn,
                title = stringResource(R.string.perm_location_title),
                description = stringResource(R.string.perm_location_desc),
                granted = locationGranted,
                testTag = "request_location_permission_button",
                onRequest = {
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(
                    icon = Icons.Filled.Notifications,
                    title = stringResource(R.string.perm_notif_title),
                    description = stringResource(R.string.perm_notif_desc),
                    granted = notifGranted,
                    testTag = "request_notif_permission_button",
                    onRequest = {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            GoldPrimaryButton(
                text = stringResource(R.string.perm_continue),
                testTag = "permissions_continue_button",
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    testTag: String,
    onRequest: () -> Unit
) {
    ObsidianCard(copperBorder = granted) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (granted) EmeraldContainer else MaterialTheme.colorScheme.primaryContainer)
                    .border(
                        1.dp,
                        if (granted) EmeraldOnline.copy(alpha = 0.5f) else HairlineCopper,
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                    contentDescription = title,
                    tint = if (granted) EmeraldOnline else BurnishedGold
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                Text(
                    text = stringResource(R.string.perm_granted),
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldOnline,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                OutlinedButton(
                    onClick = onRequest,
                    border = BorderStroke(1.dp, BurnishedGold),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(
                        text = stringResource(R.string.perm_grant_action),
                        color = ChampagneGold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun mauriTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BurnishedGold,
    unfocusedBorderColor = HairlineSlate,
    focusedLabelColor = ChampagneGold,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = BurnishedGold,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
)
