package com.nate.taichungbus.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** 取得目前位置的輔助工具（不依賴 Google Play Services）。 */
object LocationHelper {

    private const val TAG = "LocationHelper"

    /** 上次位置可接受的最大年齡（毫秒）。 */
    private const val FRESH_MS = 5 * 60 * 1000L

    /** 是否已取得定位權限。 */
    fun hasPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    /** 取得目前位置；10 秒內取不到就回傳 null。 */
    suspend fun currentLocation(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

        val cached = providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
        if (cached != null && System.currentTimeMillis() - cached.time < FRESH_MS) return cached

        val provider = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return cached
        return withTimeoutOrNull(10_000L) { awaitSingleUpdate(manager, provider) } ?: cached
    }

    /** 要求一次位置更新（取到第一筆就結束）。 */
    private suspend fun awaitSingleUpdate(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(location)
                }

                @Deprecated("Android 29 起不再回呼")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) = Unit
            }
            try {
                manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            } catch (e: SecurityException) {
                Log.e(TAG, "要求位置更新被拒絕", e)
                if (continuation.isActive) continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        }
}
