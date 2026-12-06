package com.example.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedAddress(
    val latitude: Double,
    val longitude: Double,
    val exactAddress: String,
    val postalCode: String,
    val city: String,
    val publicAreaLabel: String
)

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Fetches a single foreground GPS fix via FusedLocationProviderClient.
     * Never tracks the customer permanently in the background.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val high = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(8_000L) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }.also { if (it == null) cts.cancel() }
        } catch (_: Exception) {
            null
        }
        if (high != null) return high.latitude to high.longitude

        val balanced = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(5_000L) {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
            }.also { if (it == null) cts.cancel() }
        } catch (_: Exception) {
            null
        }
        if (balanced != null) return balanced.latitude to balanced.longitude

        return try {
            val last = withTimeoutOrNull(3_000L) { client.lastLocation.await() }
            if (last != null) last.latitude to last.longitude else null
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ResolvedAddress? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val localeEs = Locale.Builder().setLanguage("es").setRegion("ES").build()
        val geocoder = Geocoder(context, localeEs)
        val address = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        cont.resume(list.firstOrNull())
                    }
                }
            } else {
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        } ?: return@withContext null

        val street = listOfNotNull(address.thoroughfare, address.subThoroughfare)
            .joinToString(" ")
            .ifBlank { address.getAddressLine(0) ?: "" }
        val city = address.locality ?: address.subAdminArea ?: address.adminArea ?: "Madrid"
        val postal = address.postalCode?.filter { it.isDigit() }?.take(5) ?: ""
        val neighborhood = address.subLocality ?: address.locality ?: city
        val areaLabel = if (neighborhood != city) "$neighborhood, $city" else city

        ResolvedAddress(
            latitude = latitude,
            longitude = longitude,
            exactAddress = street.take(200),
            postalCode = postal,
            city = city.take(80),
            publicAreaLabel = areaLabel.take(120)
        )
    }
}
