package com.mauridev.mauribarberpro.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object ProLocationHelper {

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
     * Fetches a single foreground GPS fix without starting background tracking.
     * Used to center the radar map on the barber's real location and to attach
     * fresh coordinates when the barber explicitly taps "ESTOY DISPONIBLE".
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)

        val highAccuracy = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(8_000L) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }.also { if (it == null) cts.cancel() }
        } catch (_: Exception) {
            null
        }
        if (highAccuracy != null) return highAccuracy

        val balanced = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(5_000L) {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
            }.also { if (it == null) cts.cancel() }
        } catch (_: Exception) {
            null
        }
        if (balanced != null) return balanced

        return try {
            withTimeoutOrNull(3_000L) {
                client.lastLocation.await()
            }
        } catch (_: Exception) {
            null
        }
    }
}
