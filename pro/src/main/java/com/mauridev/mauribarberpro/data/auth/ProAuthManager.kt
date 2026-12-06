package com.mauridev.mauribarberpro.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.mauridev.mauribarberpro.R
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

sealed interface ProSmsResult {
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken
    ) : ProSmsResult
    data class AutoVerified(val user: FirebaseUser) : ProSmsResult
    data class Error(val message: String) : ProSmsResult
}

class ProAuthManager(
    private val context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val credentialManager = CredentialManager.create(context)

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val authStateFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun sendSmsCode(
        activity: Activity,
        e164Phone: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onResult: (ProSmsResult) -> Unit
    ) {
        auth.setLanguageCode("es")
        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    auth.signInWithCredential(credential)
                        .addOnSuccessListener { res ->
                            val user = res.user
                            if (user != null) onResult(ProSmsResult.AutoVerified(user))
                            else onResult(ProSmsResult.Error("No se pudo iniciar sesión automáticamente."))
                        }
                        .addOnFailureListener { e ->
                            onResult(ProSmsResult.Error(friendlyAuthError(e)))
                        }
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    Log.w(TAG, "Phone Auth failed", e)
                    onResult(ProSmsResult.Error(friendlyAuthError(e)))
                }

                override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    onResult(ProSmsResult.CodeSent(verificationId, token))
                }
            })

        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun verifySmsOtp(verificationId: String, smsCode: String): Result<FirebaseUser> =
        runCatching {
            val credential = PhoneAuthProvider.getCredential(verificationId, smsCode.trim())
            val result = auth.signInWithCredential(credential).await()
            result.user ?: error("Usuario no disponible tras verificación SMS")
        }.recoverCatching { throw IllegalStateException(friendlyAuthError(it)) }

    /**
     * Secondary Google Sign-In via Jetpack Credential Manager (`GetSignInWithGoogleOption`).
     * Uses single option and explicit Activity context.
     */
    suspend fun signInWithGoogle(activity: Activity): Result<FirebaseUser> = runCatching {
        val webClientId = context.getString(R.string.default_web_client_id)
        val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val response = credentialManager.getCredential(activity, request)
        val cred = response.credential
        if (cred !is CustomCredential ||
            cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            error("Credencial de Google no válida.")
        }

        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
        val authResult = auth.signInWithCredential(firebaseCred).await()
        authResult.user ?: error("No se pudo completar el acceso con Google.")
    }.recoverCatching { throwable ->
        val message = when (throwable) {
            is GetCredentialCancellationException -> "Inicio de sesión cancelado."
            is NoCredentialException -> "No hay cuentas de Google disponibles en este dispositivo."
            is GetCredentialException -> "Error al conectar con Google: ${throwable.errorMessage ?: throwable.message}"
            else -> friendlyAuthError(throwable)
        }
        throw IllegalStateException(message)
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                auth.signOut()
            } catch (e: Exception) {
                Log.w(TAG, "Firebase signOut warning: ${e.message}")
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "CredentialManager clear warning: ${e.message}")
            }
        }
    }

    private fun friendlyAuthError(e: Throwable): String {
        val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
        val raw = e.message.orEmpty()
        return when {
            code == "ERROR_OPERATION_NOT_ALLOWED" ||
                raw.contains("17006") ||
                raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                raw.contains("not allowed", ignoreCase = true) ||
                raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                "Firebase rechazó el SMS (código 17006). Comprueba en el proyecto gen-lang-client-0081282146: 1) Teléfono activado, 2) Política de regiones SMS con España (+34), 3) Plan Blaze o número de prueba, y 4) Play Integrity API activa. Mientras tanto, entra al instante con Google."
            code == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
                code == "ERROR_APP_NOT_AUTHORIZED" ||
                raw.contains("17093") ||
                raw.contains("reCAPTCHA", ignoreCase = true) ||
                raw.contains("CAPTCHA", ignoreCase = true) ||
                raw.contains("Play Integrity", ignoreCase = true) ->
                "No se pudo completar la verificación reCAPTCHA/Play Integrity en este dispositivo. Usa «Continuar con Google» o un número de prueba de Firebase Console."
            code == "ERROR_INVALID_VERIFICATION_CODE" ||
                raw.contains("INVALID_VERIFICATION_CODE", ignoreCase = true) ->
                "Código SMS incorrecto. Comprueba los 6 dígitos."
            code == "ERROR_SESSION_EXPIRED" ||
                raw.contains("SESSION_EXPIRED", ignoreCase = true) ->
                "El código SMS ha expirado. Solicita uno nuevo."
            code == "ERROR_TOO_MANY_REQUESTS" ||
                code == "ERROR_QUOTA_EXCEEDED" ||
                raw.contains("TOO_MANY_REQUESTS", ignoreCase = true) ->
                "Demasiados intentos. Espera unos minutos antes de reintentar o entra con Google."
            raw.contains("NETWORK", ignoreCase = true) ->
                "Sin conexión a internet. Revisa tu red e inténtalo de nuevo."
            else -> raw.ifBlank { "No se pudo completar la autenticación." }
        }
    }

    companion object {
        private const val TAG = "ProAuthManager"
    }
}
