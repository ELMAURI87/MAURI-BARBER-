package com.mauridev.mauribarberpro.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.mauridev.mauribarberpro.ProApplication
import com.mauridev.mauribarberpro.ProMainActivity
import com.mauridev.mauribarberpro.data.model.HeartbeatHealth
import com.mauridev.mauribarberpro.data.model.LocationTelemetryState
import com.mauridev.mauribarberpro.data.repository.ProBackendClient
import com.mauridev.mauribarberpro.data.repository.ProRealtimeLocationRepo
import com.mauridev.mauribarberpro.domain.ProDomainLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Play-policy-compliant Android Foreground Service (`FOREGROUND_SERVICE_TYPE_LOCATION`).
 *
 * - Active ONLY when the barber explicitly switches availability ON or is en route to an accepted service.
 * - Never performs hidden tracking; displays a persistent notification with a one-tap Disconnect action.
 * - Dynamically adapts GPS cadence: ~30s when available & idle, ~7s (5-10s) during active transit.
 * - Monitors network connectivity & heartbeat expiry so brief mobile blips never falsely disconnect the barber.
 */
class ProLocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private val rtdbRepo = ProRealtimeLocationRepo()
    private val backendClient = ProBackendClient()

    private var presenceDetach: (() -> Unit)? = null
    private var heartbeatWatchdogJob: Job? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var isEnRouteMode: Boolean = false
    private var isAvailableForNewOffers: Boolean = true
    private var maxRadiusKm: Double = 12.0
    private var serviceModes: List<String> = listOf("HOME")
    private var serviceIds: List<String> = emptyList()
    private var activeBookingId: String? = null
    private var lastKnownLocation: Location? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            lastKnownLocation = loc
            publishLocationSample(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        registerNetworkMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndDisconnect()
                return START_NOT_STICKY
            }

            ACTION_START_OR_UPDATE -> {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid == null || !hasLocationPermission()) {
                    Log.w(TAG, "Missing auth or location permission; stopping service.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                isEnRouteMode = intent.getBooleanExtra(EXTRA_EN_ROUTE, false)
                isAvailableForNewOffers = intent.getBooleanExtra(EXTRA_AVAILABLE, !isEnRouteMode)
                maxRadiusKm = intent.getDoubleExtra(EXTRA_MAX_RADIUS_KM, 12.0)
                serviceModes = intent.getStringArrayListExtra(EXTRA_SERVICE_MODES) ?: listOf("HOME")
                serviceIds = intent.getStringArrayListExtra(EXTRA_SERVICE_IDS) ?: emptyList()
                activeBookingId = intent.getStringExtra(EXTRA_ACTIVE_BOOKING_ID)?.takeIf { it.isNotBlank() }

                promoteToForeground()
                if (presenceDetach == null) {
                    presenceDetach = rtdbRepo.bindBarberPresence(uid)
                }
                startLocationUpdates()
                startHeartbeatWatchdog()
            }
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        val notification = buildTrackingNotification(isEnRouteMode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildTrackingNotification(enRoute: Boolean): Notification {
        val openIntent = Intent(this, ProMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ProLocationTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (enRoute) {
            "MAURI BARBER PRO · En desplazamiento"
        } else {
            "MAURI BARBER PRO · Disponible"
        }
        val body = if (enRoute) {
            "Actualizando GPS cada 5-10 s para tu servicio activo."
        } else {
            "GPS activo cada ~30 s para recibir solicitudes cercanas."
        }

        return NotificationCompat.Builder(this, ProApplication.CHANNEL_ACTIVE_TRACKING)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Desconectar",
                stopPending
            )
            .build()
    }

    private fun startLocationUpdates() {
        if (!hasLocationPermission()) return
        try {
            fusedClient.removeLocationUpdates(locationCallback)
            val intervalMs = ProDomainLogic.computeLocationIntervalMs(isEnRouteMode)
            val minIntervalMs = ProDomainLogic.computeLocationMinIntervalMs(isEnRouteMode)
            val priority = if (isEnRouteMode) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }

            val request = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(minIntervalMs)
                .setWaitForAccurateLocation(false)
                .build()

            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    lastKnownLocation = loc
                    publishLocationSample(loc)
                }
            }

            _telemetryState.update {
                it.copy(
                    isTracking = true,
                    isEnRouteMode = isEnRouteMode,
                    heartbeat = HeartbeatHealth.HEALTHY,
                    lastError = null
                )
            }
        } catch (se: SecurityException) {
            Log.e(TAG, "Location permission revoked", se)
            _telemetryState.update { it.copy(lastError = "Permiso de ubicación revocado.") }
            stopSelf()
        }
    }

    private fun publishLocationSample(location: Location) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val speed = if (location.hasSpeed()) location.speed else 0f
        val heading = if (location.hasBearing()) location.bearing else 0f
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f

        _telemetryState.update {
            it.copy(
                isTracking = true,
                isEnRouteMode = isEnRouteMode,
                lat = location.latitude,
                lng = location.longitude,
                accuracyMeters = accuracy,
                speedMps = speed,
                heading = heading
            )
        }

        serviceScope.launch {
            val result = rtdbRepo.publishBarberLocation(
                uid = uid,
                lat = location.latitude,
                lng = location.longitude,
                accuracyMeters = accuracy,
                speedMps = speed,
                heading = heading,
                available = isAvailableForNewOffers,
                maxRadiusKm = maxRadiusKm,
                serviceModes = serviceModes,
                serviceIds = serviceIds,
                activeBookingId = activeBookingId
            )
            result.onSuccess { publishedAt ->
                _telemetryState.update {
                    it.copy(
                        lastPublishedAtMs = publishedAt,
                        heartbeat = HeartbeatHealth.HEALTHY,
                        lastError = null
                    )
                }
            }.onFailure { err ->
                Log.w(TAG, "GPS RTDB publish error (will retry): ${err.message}")
                _telemetryState.update { state ->
                    state.copy(
                        heartbeat = ProDomainLogic.evaluateHeartbeat(
                            isTracking = true,
                            lastPublishedAtMs = state.lastPublishedAtMs,
                            nowMs = System.currentTimeMillis(),
                            isNetworkConnected = state.isNetworkConnected
                        ),
                        lastError = err.message
                    )
                }
            }
        }
    }

    private fun startHeartbeatWatchdog() {
        heartbeatWatchdogJob?.cancel()
        heartbeatWatchdogJob = serviceScope.launch {
            while (isActive) {
                delay(15_000L)
                val now = System.currentTimeMillis()
                val current = _telemetryState.value
                val health = ProDomainLogic.evaluateHeartbeat(
                    isTracking = current.isTracking,
                    lastPublishedAtMs = current.lastPublishedAtMs,
                    nowMs = now,
                    isNetworkConnected = current.isNetworkConnected
                )
                _telemetryState.update { it.copy(heartbeat = health) }

                // If network recovered and last publish is stale, immediately republish last location
                val cachedLoc = lastKnownLocation
                if (current.isNetworkConnected &&
                    health == HeartbeatHealth.RECONNECTING &&
                    cachedLoc != null
                ) {
                    publishLocationSample(cachedLoc)
                }
            }
        }
    }

    private fun registerNetworkMonitor() {
        val cm = connectivityManager ?: return
        val activeCaps = cm.getNetworkCapabilities(cm.activeNetwork)
        val initialConnected = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        _telemetryState.update { it.copy(isNetworkConnected = initialConnected) }

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _telemetryState.update {
                    it.copy(
                        isNetworkConnected = true,
                        heartbeat = if (it.isTracking) HeartbeatHealth.HEALTHY else HeartbeatHealth.IDLE
                    )
                }
                lastKnownLocation?.let { publishLocationSample(it) }
            }

            override fun onLost(network: Network) {
                _telemetryState.update {
                    it.copy(
                        isNetworkConnected = false,
                        heartbeat = if (it.isTracking) HeartbeatHealth.RECONNECTING else HeartbeatHealth.IDLE
                    )
                }
            }
        }
        networkCallback = cb
        try {
            cm.registerDefaultNetworkCallback(cb)
        } catch (e: Exception) {
            Log.w(TAG, "registerDefaultNetworkCallback failed: ${e.message}")
        }
    }

    private fun stopTrackingAndDisconnect() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        fusedClient.removeLocationUpdates(locationCallback)
        heartbeatWatchdogJob?.cancel()
        presenceDetach?.invoke()
        presenceDetach = null

        _telemetryState.update {
            it.copy(
                isTracking = false,
                isEnRouteMode = false,
                heartbeat = HeartbeatHealth.IDLE
            )
        }

        if (uid != null) {
            serviceScope.launch {
                rtdbRepo.removeBarberLocationAndSetOffline(uid)
                backendClient.updateBarberAvailability(online = false, available = false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun onDestroy() {
        fusedClient.removeLocationUpdates(locationCallback)
        heartbeatWatchdogJob?.cancel()
        presenceDetach?.invoke()
        networkCallback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        serviceScope.cancel()
        _telemetryState.update { it.copy(isTracking = false, heartbeat = HeartbeatHealth.IDLE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "ProLocationService"
        private const val NOTIFICATION_ID = 4401

        const val ACTION_START_OR_UPDATE = "com.mauridev.mauribarberpro.ACTION_START_TRACKING"
        const val ACTION_STOP = "com.mauridev.mauribarberpro.ACTION_STOP_TRACKING"

        const val EXTRA_EN_ROUTE = "extra_en_route"
        const val EXTRA_AVAILABLE = "extra_available"
        const val EXTRA_MAX_RADIUS_KM = "extra_max_radius_km"
        const val EXTRA_SERVICE_MODES = "extra_service_modes"
        const val EXTRA_SERVICE_IDS = "extra_service_ids"
        const val EXTRA_ACTIVE_BOOKING_ID = "extra_active_booking_id"

        private val _telemetryState = MutableStateFlow(LocationTelemetryState())
        val telemetryState: StateFlow<LocationTelemetryState> = _telemetryState.asStateFlow()

        fun startOrUpdate(
            context: Context,
            enRoute: Boolean,
            available: Boolean,
            maxRadiusKm: Double,
            serviceModes: List<String>,
            serviceIds: List<String>,
            activeBookingId: String? = null
        ) {
            val intent = Intent(context, ProLocationTrackingService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_EN_ROUTE, enRoute)
                putExtra(EXTRA_AVAILABLE, available)
                putExtra(EXTRA_MAX_RADIUS_KM, maxRadiusKm)
                putStringArrayListExtra(EXTRA_SERVICE_MODES, ArrayList(serviceModes))
                putStringArrayListExtra(EXTRA_SERVICE_IDS, ArrayList(serviceIds))
                if (!activeBookingId.isNullOrBlank()) {
                    putExtra(EXTRA_ACTIVE_BOOKING_ID, activeBookingId)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ProLocationTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, ProLocationTrackingService::class.java))
            }
        }
    }
}
