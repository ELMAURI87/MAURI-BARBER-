package com.mauridev.mauribarberpro.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.mauridev.mauribarberpro.R
import com.mauridev.mauribarberpro.ui.theme.ProCopper
import com.mauridev.mauribarberpro.ui.theme.ProEmerald
import com.mauridev.mauribarberpro.ui.theme.ProGold
import com.mauridev.mauribarberpro.ui.theme.ProObsidian
import com.mauridev.mauribarberpro.ui.theme.ProSurfaceElevated
import kotlin.math.min

/**
 * Fullscreen dark-luxury Google Maps SDK surface for MAURI BARBER PRO.
 * Automatically renders live Google Maps when a valid MAPS_API_KEY is configured,
 * and falls back gracefully to a precision dark telemetry radar canvas when MAPS_API_KEY is placeholder.
 */
@Composable
fun ProMapView(
    barberLat: Double?,
    barberLng: Double?,
    isAvailable: Boolean,
    radiusKm: Double,
    destinationLat: Double? = null,
    destinationLng: Double? = null,
    destinationLabel: String? = null,
    showRouteLine: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val hasLocationPermission = remember(context, barberLat, barberLng, isAvailable) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }
    val hasValidMapsKey = remember(context) {
        if (isRobolectric) return@remember false
        runCatching {
            val ai = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            val key = ai.metaData?.getString("com.google.android.geo.API_KEY").orEmpty()
            key.isNotBlank() && !key.contains("MY_GOOGLE_MAPS_API_KEY") && key.length > 20
        }.getOrDefault(false)
    }

    val centerLat = barberLat ?: destinationLat ?: 40.4168
    val centerLng = barberLng ?: destinationLng ?: -3.7038

    if (hasValidMapsKey) {
        val mapStyle = remember(context) {
            runCatching {
                MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark_luxury)
            }.getOrNull()
        }
        val cameraState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(centerLat, centerLng), 13.5f)
        }

        LaunchedEffect(centerLat, centerLng, destinationLat, destinationLng) {
            val target = if (destinationLat != null && destinationLng != null && showRouteLine) {
                LatLng((centerLat + destinationLat) / 2.0, (centerLng + destinationLng) / 2.0)
            } else {
                LatLng(centerLat, centerLng)
            }
            try {
                cameraState.animate(CameraUpdateFactory.newLatLngZoom(target, 13.5f))
            } catch (_: Exception) {
                cameraState.position = CameraPosition.fromLatLngZoom(target, 13.5f)
            }
        }

        GoogleMap(
            modifier = modifier.fillMaxSize(),
            cameraPositionState = cameraState,
            properties = MapProperties(
                mapStyleOptions = mapStyle,
                isMyLocationEnabled = hasLocationPermission
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                compassEnabled = true,
                myLocationButtonEnabled = false,
                mapToolbarEnabled = false
            )
        ) {
            if (barberLat != null && barberLng != null) {
                val barberPos = LatLng(barberLat, barberLng)
                Marker(
                    state = MarkerState(position = barberPos),
                    title = "Tu posición profesional",
                    snippet = if (isAvailable) "Visible en mapa de clientes" else "En servicio / desconectado",
                    icon = BitmapDescriptorFactory.defaultMarker(
                        if (isAvailable) BitmapDescriptorFactory.HUE_GREEN
                        else BitmapDescriptorFactory.HUE_YELLOW
                    )
                )
                Circle(
                    center = barberPos,
                    radius = radiusKm * 1000.0,
                    fillColor = (if (isAvailable) ProEmerald else ProGold).copy(alpha = 0.08f),
                    strokeColor = (if (isAvailable) ProEmerald else ProGold).copy(alpha = 0.45f),
                    strokeWidth = 2f
                )
            }

            if (destinationLat != null && destinationLng != null) {
                val destPos = LatLng(destinationLat, destinationLng)
                Marker(
                    state = MarkerState(position = destPos),
                    title = destinationLabel ?: "Destino del cliente",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                )
                if (showRouteLine && barberLat != null && barberLng != null) {
                    Polyline(
                        points = listOf(LatLng(barberLat, barberLng), destPos),
                        color = ProGold,
                        width = 10f
                    )
                }
            }
        }
    } else {
        DarkRadarFallbackCanvas(
            barberLat = barberLat,
            barberLng = barberLng,
            isAvailable = isAvailable,
            radiusKm = radiusKm,
            destinationLat = destinationLat,
            destinationLng = destinationLng,
            destinationLabel = destinationLabel,
            showRouteLine = showRouteLine,
            modifier = modifier
        )
    }
}

@Composable
private fun DarkRadarFallbackCanvas(
    barberLat: Double?,
    barberLng: Double?,
    isAvailable: Boolean,
    radiusKm: Double,
    destinationLat: Double?,
    destinationLng: Double?,
    destinationLabel: String?,
    showRouteLine: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isAvailable) ProEmerald else ProGold

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B0F19), ProObsidian, Color(0xFF0E131F))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.38f
            val maxR = min(size.width, size.height) * 0.42f

            // Subtle architectural road grid
            val gridColor = Color(0xFF1E293B).copy(alpha = 0.45f)
            val step = 56.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }

            // Concentric coverage radar rings
            listOf(0.35f, 0.65f, 0.95f).forEach { factor ->
                drawCircle(
                    color = accent.copy(alpha = 0.22f),
                    radius = maxR * factor,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                )
            }
            drawCircle(
                color = accent.copy(alpha = 0.08f),
                radius = maxR * 0.65f,
                center = Offset(cx, cy)
            )

            // Route line & destination pin when active offer/job exists
            if (destinationLat != null && destinationLng != null) {
                val destOffset = Offset(cx + maxR * 0.48f, cy - maxR * 0.36f)
                if (showRouteLine) {
                    drawLine(
                        color = ProGold,
                        start = Offset(cx, cy),
                        end = destOffset,
                        strokeWidth = 4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f))
                    )
                }
                drawCircle(ProCopper.copy(alpha = 0.28f), radius = 18.dp.toPx(), center = destOffset)
                drawCircle(ProCopper, radius = 8.dp.toPx(), center = destOffset)
            }

            // Barber live GPS beacon
            drawCircle(accent.copy(alpha = 0.24f), radius = 20.dp.toPx(), center = Offset(cx, cy))
            drawCircle(accent, radius = 9.dp.toPx(), center = Offset(cx, cy))
            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
        }

        // Real GPS telemetry badge (never fake coordinates)
        Surface(
            color = ProSurfaceElevated.copy(alpha = 0.90f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 80.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Posición GPS",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (barberLat != null && barberLng != null) {
                            "GPS real · %.4f, %.4f".format(barberLat, barberLng)
                        } else {
                            "Esperando señal GPS del dispositivo"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = buildString {
                        append("Radio activo: ${radiusKm.toInt()} km")
                        if (!destinationLabel.isNullOrBlank()) {
                            append(" · Destino: $destinationLabel")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
