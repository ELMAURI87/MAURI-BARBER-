package com.example.core.firebase

import android.util.Log
import com.example.core.model.CreateBookingResult
import com.example.core.model.NearbyBarberMatch
import com.example.core.model.PaymentIntentResult
import com.example.core.model.PaymentMethod
import com.example.core.model.ServiceMode
import com.google.firebase.Firebase
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Typed client for the shared Mauri Barber Cloud Functions v2 backend (region: europe-west1).
 * Never fakes responses: surfaces clear actionable Spanish messages if Cloud Functions
 * are not yet deployed on a Blaze plan or return a domain precondition error.
 */
class MauriBarberBackendClient(
    private val functions: FirebaseFunctions = Firebase.functions(FUNCTIONS_REGION)
) {

    suspend fun findNearbyBarbers(
        lat: Double,
        lng: Double,
        serviceIds: List<String>,
        serviceMode: ServiceMode,
        scheduledAtIso: String? = null,
        shopId: String? = null,
        maxResults: Int = 10
    ): Result<List<NearbyBarberMatch>> = runSafe("findNearbyBarbers") {
        val payload = hashMapOf<String, Any?>(
            "lat" to lat,
            "lng" to lng,
            "serviceIds" to serviceIds,
            "serviceMode" to serviceMode.name,
            "maxResults" to maxResults
        ).apply {
            if (scheduledAtIso != null) put("scheduledAtIso", scheduledAtIso)
            if (!shopId.isNullOrBlank()) put("shopId", shopId)
        }

        val result = functions.getHttpsCallable("findNearbyBarbers").call(payload).await()
        val data = result.getData() as? Map<*, *> ?: emptyMap<Any, Any>()
        val rawBarbers = data["barbers"] as? List<*> ?: emptyList<Any>()
        rawBarbers.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val barberId = m["barberId"] as? String ?: return@mapNotNull null
            NearbyBarberMatch(
                barberId = barberId,
                distanceKm = (m["distanceKm"] as? Number)?.toDouble() ?: 0.0,
                etaMinutes = (m["etaMinutes"] as? Number)?.toInt() ?: 0,
                distanceSource = (m["distanceSource"] as? String) ?: "geodesic_fallback",
                ratingAvg = (m["ratingAvg"] as? Number)?.toDouble() ?: 0.0,
                maxRadiusKm = (m["maxRadiusKm"] as? Number)?.toDouble() ?: 10.0,
                lat = (m["lat"] as? Number)?.toDouble() ?: lat,
                lng = (m["lng"] as? Number)?.toDouble() ?: lng
            )
        }
    }

    suspend fun createBooking(
        serviceIds: List<String>,
        serviceMode: ServiceMode,
        shopId: String?,
        preferredBarberId: String?,
        paymentMethod: PaymentMethod,
        scheduledAtIso: String,
        publicAreaLabel: String,
        exactAddress: String,
        floorDoor: String?,
        postalCode: String,
        city: String,
        exactLat: Double,
        exactLng: Double,
        accessNotes: String?,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<CreateBookingResult> = runSafe("createBooking") {
        val addressMap = hashMapOf<String, Any?>(
            "exactAddress" to exactAddress.trim(),
            "postalCode" to postalCode.trim(),
            "city" to city.trim(),
            "exactLat" to exactLat,
            "exactLng" to exactLng
        ).apply {
            floorDoor?.trim()?.takeIf { it.isNotEmpty() }?.let { put("floorDoor", it) }
            accessNotes?.trim()?.takeIf { it.isNotEmpty() }?.let { put("accessNotes", it) }
        }

        val payload = hashMapOf<String, Any?>(
            "serviceIds" to serviceIds,
            "serviceMode" to serviceMode.name,
            "shopId" to shopId?.takeIf { it.isNotBlank() },
            "preferredBarberId" to preferredBarberId?.takeIf { it.isNotBlank() },
            "paymentMethod" to paymentMethod.name,
            "scheduledAtIso" to scheduledAtIso,
            "idempotencyKey" to idempotencyKey,
            "publicAreaLabel" to publicAreaLabel.trim(),
            "address" to addressMap
        )

        val result = functions.getHttpsCallable("createBooking").call(payload).await()
        val data = result.getData() as? Map<*, *>
            ?: throw IllegalStateException("Respuesta vacía del servidor al crear la reserva.")
        val bookingId = data["bookingId"] as? String
            ?: throw IllegalStateException("El servidor no devolvió bookingId.")
        val dispatch = data["dispatch"] as? Map<*, *>

        CreateBookingResult(
            bookingId = bookingId,
            deduplicated = data["deduplicated"] as? Boolean ?: false,
            dispatchStatus = dispatch?.get("status") as? String,
            offeredBarberId = dispatch?.get("offeredBarberId") as? String
        )
    }

    suspend fun cancelBooking(bookingId: String, reason: String): Result<Unit> =
        runSafe("cancelBooking") {
            val payload = hashMapOf(
                "bookingId" to bookingId,
                "reason" to reason.trim()
            )
            functions.getHttpsCallable("cancelBooking").call(payload).await()
        }

    suspend fun expireBookingOffer(bookingId: String): Result<String?> =
        runSafe("expireBookingOffer") {
            val result = functions.getHttpsCallable("expireBookingOffer")
                .call(hashMapOf("bookingId" to bookingId))
                .await()
            val data = result.getData() as? Map<*, *>
            data?.get("nextStatus") as? String
        }

    suspend fun createPaymentIntent(bookingId: String): Result<PaymentIntentResult> =
        runSafe("createPaymentIntent") {
            val result = functions.getHttpsCallable("createPaymentIntent")
                .call(hashMapOf("bookingId" to bookingId))
                .await()
            val data = result.getData() as? Map<*, *>
                ?: throw IllegalStateException("Respuesta inválida de createPaymentIntent.")
            val clientSecret = data["clientSecret"] as? String
                ?: throw IllegalStateException("No se recibió clientSecret de Stripe.")
            PaymentIntentResult(
                paymentId = (data["paymentId"] as? String) ?: bookingId,
                clientSecret = clientSecret,
                amountCents = (data["amountCents"] as? Number)?.toLong() ?: 0L,
                currency = (data["currency"] as? String) ?: "EUR"
            )
        }

    suspend fun deleteUserAccount(): Result<Unit> = runSafe("deleteUserAccount") {
        functions.getHttpsCallable("deleteUserAccount").call(emptyMap<String, Any>()).await()
    }

    private suspend fun <T> runSafe(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFunctionsException) {
        Log.e(TAG, "Cloud Function $name failed [${e.code}]: ${e.message}", e)
        val friendly = when (e.code) {
            FirebaseFunctionsException.Code.NOT_FOUND ->
                "La función de servidor «$name» aún no está desplegada en europe-west1. Ejecuta `firebase deploy --only functions`."
            FirebaseFunctionsException.Code.UNAVAILABLE ->
                "No se puede contactar con el servidor de Mauri Barber. Comprueba tu conexión."
            FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                "Tu sesión ha expirado. Inicia sesión de nuevo."
            else -> e.message ?: "Error del servidor al ejecutar $name."
        }
        Result.failure(IllegalStateException(friendly, e))
    } catch (e: Exception) {
        Log.e(TAG, "Cloud Function $name error: ${e.message}", e)
        Result.failure(e)
    }

    companion object {
        private const val TAG = "MauriBackendClient"
        const val FUNCTIONS_REGION = "europe-west1"
    }
}
