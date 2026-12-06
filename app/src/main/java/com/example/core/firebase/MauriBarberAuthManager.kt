package com.example.core.firebase

import android.app.Activity
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val AUTH_TAG = "Auth"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Initiates real Firebase Phone Authentication SMS verification (default prefix +34 in UI).
 * Note: Phone Auth provider must be enabled in Firebase Console -> Authentication -> Sign-in method.
 */
fun startPhoneNumberVerification(
    activity: Activity,
    phoneNumberE164: String,
    resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
    onInstantVerified: (PhoneAuthCredential) -> Unit,
    onVerificationFailed: (String) -> Unit
) {
    try {
        val auth = Firebase.auth
        auth.setLanguageCode("es")
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onInstantVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(AUTH_TAG, "Phone verification failed: ${e.message}", e)
                val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
                val raw = e.message.orEmpty()
                val friendly = when {
                    code == "ERROR_OPERATION_NOT_ALLOWED" ||
                        raw.contains("17006") ||
                        raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                        raw.contains("not allowed", ignoreCase = true) ||
                        raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                        "Firebase rechazó el SMS (código 17006). Comprueba en el proyecto gen-lang-client-0081282146: 1) Teléfono activado, 2) Política de regiones SMS con España (+34) permitida, 3) Plan Blaze o número de prueba, y 4) Play Integrity API activa. Vuelve a intentarlo cuando el proveedor SMS esté habilitado."
                    code == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
                        code == "ERROR_APP_NOT_AUTHORIZED" ||
                        raw.contains("17093") ||
                        raw.contains("reCAPTCHA", ignoreCase = true) ||
                        raw.contains("CAPTCHA", ignoreCase = true) ||
                        raw.contains("Play Integrity", ignoreCase = true) ->
                        "No se pudo completar la verificación reCAPTCHA/Play Integrity en este dispositivo. Prueba con un número de prueba configurado en Firebase Console o inténtalo más tarde."
                    code == "ERROR_TOO_MANY_REQUESTS" ||
                        code == "ERROR_QUOTA_EXCEEDED" ||
                        raw.contains("TOO_MANY_REQUESTS", ignoreCase = true) ->
                        "Demasiados intentos recientes. Espera unos minutos antes de solicitar otro SMS."
                    code == "ERROR_INVALID_PHONE_NUMBER" ||
                        raw.contains("INVALID_PHONE_NUMBER", ignoreCase = true) ->
                        "Número de teléfono no válido. Comprueba el prefijo y los dígitos."
                    else -> e.localizedMessage ?: "No se pudo enviar el SMS de verificación."
                }
                onVerificationFailed(friendly)
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneNumberE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Error starting phone verification", e)
        onVerificationFailed(e.localizedMessage ?: "No se pudo iniciar la verificación SMS.")
    }
}

suspend fun verifyOtpAndSignIn(
    verificationId: String,
    otpCode: String
): Result<FirebaseUser> = try {
    val credential = PhoneAuthProvider.getCredential(verificationId, otpCode.trim())
    val authResult = Firebase.auth.signInWithCredential(credential).await()
    val user = authResult.user
        ?: throw IllegalStateException("No se pudo recuperar la sesión autenticada.")
    Result.success(user)
} catch (e: Exception) {
    Log.w(AUTH_TAG, "OTP verification failed: ${e.message}", e)
    Result.failure(e)
}

suspend fun signInWithPhoneCredential(
    credential: PhoneAuthCredential
): Result<FirebaseUser> = try {
    val authResult = Firebase.auth.signInWithCredential(credential).await()
    val user = authResult.user
        ?: throw IllegalStateException("No se pudo iniciar sesión con la credencial SMS.")
    Result.success(user)
} catch (e: Exception) {
    Log.w(AUTH_TAG, "Instant phone verification failed: ${e.message}", e)
    Result.failure(e)
}

/**
 * Signs out the Firebase phone-auth session.
 * FCM tokens are user-scoped and are never registered when there is no authenticated user.
 */
fun signOut(
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } finally {
                onSignOutComplete()
            }
        }
    }
}
