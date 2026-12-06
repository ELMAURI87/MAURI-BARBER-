package com.mauridev.mauribarberpro.data.repository

import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

data class StripeOnboardingLinkResult(
    val accountId: String,
    val onboardingUrl: String
)

class ProBackendClient(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("europe-west1")
) {

    suspend fun updateBarberAvailability(
        online: Boolean,
        available: Boolean,
        lat: Double? = null,
        lng: Double? = null,
        maxRadiusKm: Double? = null,
        accuracyMeters: Float? = null,
        heading: Float? = null
    ): Result<Unit> = runCatching {
        val payload = hashMapOf<String, Any>(
            "online" to online,
            "available" to available
        )
        if (lat != null && lng != null) {
            payload["lat"] = lat
            payload["lng"] = lng
        }
        if (maxRadiusKm != null) payload["maxRadiusKm"] = maxRadiusKm
        if (accuracyMeters != null) payload["accuracyMeters"] = accuracyMeters.toDouble()
        if (heading != null) payload["heading"] = heading.toDouble()

        functions.getHttpsCallable("updateBarberAvailability").call(payload).await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    /**
     * Atomic server-side booking acceptance. Prevents two barbers from accepting the same booking.
     */
    suspend fun acceptBooking(bookingId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("acceptBooking")
            .call(mapOf("bookingId" to bookingId))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun rejectBooking(bookingId: String, reason: String? = null): Result<Unit> = runCatching {
        val payload = mutableMapOf<String, Any>("bookingId" to bookingId)
        if (!reason.isNullOrBlank()) payload["reason"] = reason
        functions.getHttpsCallable("rejectBooking").call(payload).await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun expireBookingOffer(bookingId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("expireBookingOffer")
            .call(mapOf("bookingId" to bookingId))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun markBarberEnRoute(bookingId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("markBarberEnRoute")
            .call(mapOf("bookingId" to bookingId))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun markBarberArrived(bookingId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("markBarberArrived")
            .call(mapOf("bookingId" to bookingId))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun startService(bookingId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("startService")
            .call(mapOf("bookingId" to bookingId))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun completeBooking(bookingId: String, cashCollected: Boolean): Result<Unit> =
        runCatching {
            functions.getHttpsCallable("completeBooking")
                .call(
                    mapOf(
                        "bookingId" to bookingId,
                        "cashCollected" to cashCollected
                    )
                )
                .await()
            Unit
        }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun cancelBooking(bookingId: String, reason: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("cancelBooking")
            .call(mapOf("bookingId" to bookingId, "reason" to reason))
            .await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    /**
     * Initiates secure Stripe Connect Express hosted onboarding.
     * The app NEVER collects or stores IBAN/bank credentials directly.
     */
    suspend fun createStripeConnectAccount(
        returnUrl: String = "https://mauribarber.es/pro/stripe/return",
        refreshUrl: String = "https://mauribarber.es/pro/stripe/refresh"
    ): Result<StripeOnboardingLinkResult> = runCatching {
        val result = functions.getHttpsCallable("createStripeConnectAccount")
            .call(mapOf("returnUrl" to returnUrl, "refreshUrl" to refreshUrl))
            .await()
        @Suppress("UNCHECKED_CAST")
        val data = result.getData() as? Map<String, Any?>
            ?: error("Respuesta inesperada al iniciar Stripe Connect.")
        val url = data["onboardingUrl"] as? String
            ?: error("No se recibió la URL segura de alta en Stripe Connect.")
        val accountId = data["accountId"] as? String ?: ""
        StripeOnboardingLinkResult(accountId = accountId, onboardingUrl = url)
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    suspend fun deleteUserAccount(): Result<Unit> = runCatching {
        functions.getHttpsCallable("deleteUserAccount").call().await()
        Unit
    }.recoverCatching { throw IllegalStateException(friendlyError(it)) }

    private fun friendlyError(t: Throwable): String {
        if (t is FirebaseFunctionsException) {
            return when (t.code) {
                FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                    t.message ?: "Esta reserva ya fue aceptada por otro profesional o expiró."
                FirebaseFunctionsException.Code.PERMISSION_DENIED ->
                    t.message ?: "Tu cuenta profesional debe estar aprobada para realizar esta acción."
                FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                    "Tu sesión ha expirado. Vuelve a iniciar sesión."
                FirebaseFunctionsException.Code.UNAVAILABLE ->
                    "Servidor temporalmente no disponible. Revisa tu conexión."
                else -> t.message ?: "Error al comunicar con el servidor de Mauri Barber."
            }
        }
        return t.message ?: "No se pudo completar la operación en el servidor."
    }
}
