package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.MauriBarberApplication
import com.example.R
import com.example.core.domain.MauriBarberDomainLogic
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CharcoalMid
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineCopper
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarmCopper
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
import kotlin.math.max

data class MapPinItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val lat: Double,
    val lng: Double,
    val kind: MapPinKind
)

enum class MapPinKind {
    CUSTOMER,
    BARBER,
    SHOP
}

/**
 * Renders the real Google Maps SDK (with custom dark obsidian/copper/gold styling) when
 * MAPS_API_KEY is configured in AI Studio Secrets.
 * When MAPS_API_KEY still holds the placeholder `MY_GOOGLE_MAPS_API_KEY`, renders a safe,
 * crash-free interactive coordinate map displaying only real pins & tap-to-move coordinates.
 */
@Composable
fun MauriBarberMapView(
    centerLat: Double,
    centerLng: Double,
    pins: List<MapPinItem>,
    modifier: Modifier = Modifier,
    radiusKm: Double? = null,
    routePoints: List<Pair<Double, Double>> = emptyList(),
    allowTapToSelect: Boolean = false,
    onMapTapped: ((Double, Double) -> Unit)? = null,
    onPinSelected: ((MapPinItem) -> Unit)? = null,
    zoomLevel: Float = 13.5f,
    showOfflineBadge: Boolean = true
) {
    val context = LocalContext.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val hasLocationPermission = remember(context, centerLat, centerLng) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }
    val hasRealKey = remember(context) {
        if (isRobolectric) return@remember false
        val manifestKey = runCatching {
            val ai = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            ai.metaData?.getString("com.google.android.geo.API_KEY").orEmpty()
        }.getOrDefault("")
        val manifestValid = manifestKey.isNotBlank() &&
            !manifestKey.contains("MY_GOOGLE_MAPS_API_KEY") &&
            !manifestKey.startsWith("MY_") &&
            manifestKey.length > 20
        manifestValid || MauriBarberApplication.isRealMapsApiKey()
    }
    val safeLat = if (centerLat in -85.0..85.0 && centerLat != 0.0) centerLat else MauriBarberDomainLogic.DEFAULT_SPAIN_LAT
    val safeLng = if (centerLng in -180.0..180.0 && centerLng != 0.0) centerLng else MauriBarberDomainLogic.DEFAULT_SPAIN_LNG

    if (hasRealKey) {
        val mapStyle = remember(context) {
            try {
                MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark_luxury)
            } catch (_: Exception) {
                null
            }
        }
        val cameraPositionState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(safeLat, safeLng), zoomLevel)
        }
        LaunchedEffect(safeLat, safeLng) {
            val target = LatLng(safeLat, safeLng)
            try {
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngZoom(target, zoomLevel),
                    durationMs = 450
                )
            } catch (_: Exception) {
                cameraPositionState.position = CameraPosition.fromLatLngZoom(target, zoomLevel)
            }
        }

        GoogleMap(
            modifier = modifier.testTag("google_map_view"),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                mapStyleOptions = mapStyle,
                isMyLocationEnabled = hasLocationPermission
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                compassEnabled = false,
                myLocationButtonEnabled = false,
                mapToolbarEnabled = false
            ),
            onMapClick = { latLng ->
                if (allowTapToSelect) {
                    onMapTapped?.invoke(latLng.latitude, latLng.longitude)
                }
            }
        ) {
            if (radiusKm != null && radiusKm > 0.0) {
                Circle(
                    center = LatLng(safeLat, safeLng),
                    radius = radiusKm * 1000.0,
                    strokeColor = BurnishedGold.copy(alpha = 0.45f),
                    strokeWidth = 2f,
                    fillColor = BurnishedGold.copy(alpha = 0.07f)
                )
            }
            if (routePoints.size >= 2) {
                Polyline(
                    points = routePoints.map { LatLng(it.first, it.second) },
                    color = BurnishedGold,
                    width = 10f
                )
            }
            pins.forEach { pin ->
                val hue = when (pin.kind) {
                    MapPinKind.CUSTOMER -> BitmapDescriptorFactory.HUE_AZURE
                    MapPinKind.BARBER -> BitmapDescriptorFactory.HUE_ORANGE
                    MapPinKind.SHOP -> BitmapDescriptorFactory.HUE_YELLOW
                }
                val markerState = remember(pin.id, pin.lat, pin.lng) {
                    MarkerState(position = LatLng(pin.lat, pin.lng))
                }
                Marker(
                    state = markerState,
                    title = pin.title,
                    snippet = pin.subtitle.ifBlank { null },
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    onClick = {
                        onPinSelected?.invoke(pin)
                        false
                    }
                )
            }
        }
    } else {
        FallbackCoordinateMapCanvas(
            centerLat = safeLat,
            centerLng = safeLng,
            pins = pins,
            radiusKm = radiusKm,
            routePoints = routePoints,
            allowTapToSelect = allowTapToSelect,
            onMapTapped = onMapTapped,
            onPinSelected = onPinSelected,
            showOfflineBadge = showOfflineBadge,
            modifier = modifier
        )
    }
}

@Composable
private fun FallbackCoordinateMapCanvas(
    centerLat: Double,
    centerLng: Double,
    pins: List<MapPinItem>,
    radiusKm: Double?,
    routePoints: List<Pair<Double, Double>>,
    allowTapToSelect: Boolean,
    onMapTapped: ((Double, Double) -> Unit)?,
    onPinSelected: ((MapPinItem) -> Unit)?,
    showOfflineBadge: Boolean,
    modifier: Modifier = Modifier
) {
    // Dynamic span enclosing all real pins + center (approx 0.04 deg default ~4km)
    val latSpan = remember(centerLat, pins, radiusKm) {
        val maxDelta = pins.maxOfOrNull { kotlin.math.abs(it.lat - centerLat) } ?: 0.0
        val radiusDeg = ((radiusKm ?: 4.0) / 111.0).coerceIn(0.015, 0.35)
        max(maxDelta * 2.6, radiusDeg * 2.2)
    }
    val lngSpan = remember(centerLng, pins, latSpan) {
        val maxDelta = pins.maxOfOrNull { kotlin.math.abs(it.lng - centerLng) } ?: 0.0
        max(maxDelta * 2.6, latSpan * 1.25)
    }

    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(CharcoalMid, CharcoalDeep, ObsidianVoid)
                )
            )
            .testTag("fallback_coordinate_map")
            .pointerInput(allowTapToSelect, centerLat, centerLng, latSpan, lngSpan, pins) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    // First check if user tapped a real pin
                    val tappedPin = pins.firstOrNull { pin ->
                        val px = ((pin.lng - (centerLng - lngSpan / 2.0)) / lngSpan).toFloat() * width
                        val py = (((centerLat + latSpan / 2.0) - pin.lat) / latSpan).toFloat() * height
                        val dx = offset.x - px
                        val dy = offset.y - py
                        dx * dx + dy * dy <= 44f * 44f
                    }
                    if (tappedPin != null && onPinSelected != null) {
                        onPinSelected(tappedPin)
                    } else if (allowTapToSelect && onMapTapped != null) {
                        val newLng = (centerLng - lngSpan / 2.0) + (offset.x / width) * lngSpan
                        val newLat = (centerLat + latSpan / 2.0) - (offset.y / height) * latSpan
                        onMapTapped(
                            newLat.coerceIn(27.0, 44.5),
                            newLng.coerceIn(-19.0, 5.0)
                        )
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle architectural cartographic grid
            val step = 64.dp.toPx()
            var x = 0f
            while (x <= w) {
                drawLine(
                    color = HairlineSlate.copy(alpha = 0.28f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
                x += step
            }
            var y = 0f
            while (y <= h) {
                drawLine(
                    color = HairlineSlate.copy(alpha = 0.28f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
                y += step
            }

            // Concentric radar rings centered on customer/search target
            val center = Offset(w / 2f, h / 2f)
            val baseRadius = kotlin.math.min(w, h) * 0.16f
            listOf(1f, 2f, 3f).forEach { mult ->
                drawCircle(
                    color = HairlineCopper.copy(alpha = 0.28f / mult + 0.08f),
                    radius = baseRadius * mult,
                    center = center,
                    style = Stroke(
                        width = 1.2.dp.toPx(),
                        pathEffect = if (mult == 3f) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null
                    )
                )
            }

            fun toOffset(lat: Double, lng: Double): Offset {
                val px = ((lng - (centerLng - lngSpan / 2.0)) / lngSpan).toFloat() * w
                val py = (((centerLat + latSpan / 2.0) - lat) / latSpan).toFloat() * h
                return Offset(px.coerceIn(24f, w - 24f), py.coerceIn(24f, h - 24f))
            }

            // Real route polyline if both customer & barber GPS exist
            if (routePoints.size >= 2) {
                for (i in 0 until routePoints.lastIndex) {
                    val start = toOffset(routePoints[i].first, routePoints[i].second)
                    val end = toOffset(routePoints[i + 1].first, routePoints[i + 1].second)
                    drawLine(
                        color = BurnishedGold,
                        start = start,
                        end = end,
                        strokeWidth = 4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f))
                    )
                }
            }

            // Real pins
            pins.forEach { pin ->
                val pt = toOffset(pin.lat, pin.lng)
                val fill = when (pin.kind) {
                    MapPinKind.CUSTOMER -> EmeraldOnline
                    MapPinKind.BARBER -> BurnishedGold
                    MapPinKind.SHOP -> WarmCopper
                }
                drawCircle(color = fill.copy(alpha = 0.22f), radius = 18.dp.toPx(), center = pt)
                drawCircle(color = ObsidianVoid, radius = 9.dp.toPx(), center = pt)
                drawCircle(color = fill, radius = 6.5.dp.toPx(), center = pt)
                if (pin.kind == MapPinKind.BARBER) {
                    drawCircle(
                        color = ChampagneGold,
                        radius = 9.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        if (showOfflineBadge) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, HairlineCopper.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = WarmCopper,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.maps_key_missing_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
