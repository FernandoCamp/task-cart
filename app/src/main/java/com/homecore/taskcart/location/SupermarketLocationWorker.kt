package com.homecore.taskcart.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.homecore.taskcart.MainActivity
import com.homecore.taskcart.R
import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.remote.SyncDelta
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.remote.UnauthorizedException
import com.homecore.taskcart.notifications.ReminderChannels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class SupermarketLocationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SessionPreferences(applicationContext)
        val snapshot = prefs.getSnapshot()
        val token = snapshot.token
        if (token.isNullOrBlank() || !snapshot.settings.backgroundGeofenceEnabled) {
            return Result.success()
        }

        if (LocationPermissionHelper.getLocationPermissionState(applicationContext) !=
            LocationPermissionState.BACKGROUND_GRANTED
        ) {
            return Result.success()
        }

        val pendingAlertItems = runCatching {
            val delta = TaskCartApiClient().listItems(snapshot.serverUrl, token, since = null)
            when (delta) {
                is SyncDelta.Updates -> delta.data
                    .filter { it.kind == ItemKind.SHOPPING && !it.completed && it.alertAtSupermarket }
                    .sortedByDescending { it.urgent }
                SyncDelta.NoChanges -> emptyList()
            }
        }.getOrElse { err ->
            return if (err is UnauthorizedException) Result.success() else Result.retry()
        }

        if (pendingAlertItems.isEmpty()) {
            return Result.success()
        }

        val location = resolveCurrentOrLastLocation(applicationContext) ?: return Result.success()
        val radiusMeters = snapshot.settings.supermarketRadiusMeters.coerceIn(50, 5000)

        val nearbyMarketName = withContext(Dispatchers.IO) {
            queryNearbySupermarketName(
                latitude = location.latitude,
                longitude = location.longitude,
                radiusMeters = radiusMeters
            )
        } ?: return Result.success()

        val nowMillis = System.currentTimeMillis()
        val (lastAlertMs, _) = prefs.getLastGeofenceAlert()
        if (nowMillis - lastAlertMs < ALERT_COOLDOWN_MS) {
            return Result.success()
        }

        ReminderChannels.ensureCreated(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val itemsPreview = pendingAlertItems.take(3).joinToString(", ") { it.title }
        val extraCount = (pendingAlertItems.size - 3).coerceAtLeast(0)
        val body = if (extraCount > 0) {
            "${pendingAlertItems.size} itens: $itemsPreview (+$extraCount)"
        } else {
            "${pendingAlertItems.size} itens: $itemsPreview"
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            9002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderChannels.CHANNEL_GEOFENCE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Perto de $nearbyMarketName")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(9002, notification)
        prefs.saveLastGeofenceAlert(nowMillis, nearbyMarketName)
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCurrentOrLastLocation(context: Context): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                hasFine && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                hasFine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> null
            }
            if (provider != null) {
                val fresh = withTimeoutOrNull(10_000L) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        runCatching {
                            manager.getCurrentLocation(
                                provider,
                                signal,
                                context.mainExecutor
                            ) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (fresh != null) return fresh
            }
        }

        val providers = buildList {
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        return providers
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private fun queryNearbySupermarketName(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int
    ): String? {
        val query = """
            [out:json][timeout:8];
            (
              node["shop"~"supermarket|grocery|convenience"](around:$radiusMeters,$latitude,$longitude);
              way["shop"~"supermarket|grocery|convenience"](around:$radiusMeters,$latitude,$longitude);
            );
            out tags 5;
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        val formBody = FormBody.Builder()
            .add("data", query)
            .build()

        val request = Request.Builder()
            .url("https://overpass-api.de/api/interpreter")
            .header("User-Agent", "TaskCart-Android/1.0")
            .post(formBody)
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string().orEmpty()
                if (raw.isBlank()) return@use null
                val elements = Json.parseToJsonElement(raw).jsonObject["elements"]?.jsonArray
                    ?: return@use null
                if (elements.isEmpty()) return@use null
                val firstNamed = elements.firstNotNullOfOrNull { el ->
                    el.jsonObject["tags"]?.jsonObject?.get("name")?.jsonPrimitive?.content
                        ?.takeIf { it.isNotBlank() }
                }
                firstNamed ?: "Supermercado próximo"
            }
        }.getOrNull()
    }

    companion object {
        private const val ALERT_COOLDOWN_MS = 2L * 60L * 60L * 1000L
    }
}
