package com.nate.taichungbus.data

import android.util.Log
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 資料存取層：記憶體快取＋（去程／返程）站序與到站資料的組合。
 *
 * 路線與站牌變動極慢（快取 6 小時），到站資料只快取數秒，
 * 讓 UI 的自動更新打到官方端點時仍能合併重複請求。
 */
object BusRepository {

    private const val TAG = "BusRepository"
    private const val LIST_TTL_MS = 6 * 60 * 60 * 1000L
    private const val ROUTE_TTL_MS = 6 * 60 * 60 * 1000L
    private const val ETA_TTL_MS = 8 * 1000L
    private const val STATION_ROUTES_TTL_MS = 60 * 60 * 1000L

    private data class Entry(val expireAt: Long, val value: Any)

    private val cache = HashMap<String, Entry>()
    private val lock = Mutex()

    private suspend fun <T : Any> cached(key: String, ttlMs: Long, loader: suspend () -> T): T {
        val now = System.currentTimeMillis()
        lock.withLock {
            val hit = cache[key]
            if (hit != null && now < hit.expireAt) {
                @Suppress("UNCHECKED_CAST")
                return hit.value as T
            }
        }
        val value = loader()
        lock.withLock { cache[key] = Entry(System.currentTimeMillis() + ttlMs, value) }
        return value
    }

    /** 清除到站類快取（下拉重新整理時使用）。 */
    suspend fun invalidateEtas() {
        lock.withLock {
            cache.keys.filter { it.startsWith("eta:") || it.startsWith("station-eta:") }.forEach { cache.remove(it) }
        }
    }

    suspend fun routes(): List<BusRoute> = cached("routes", LIST_TTL_MS) { CityBusApi.fetchRoutes() }

    suspend fun stations(): List<Station> = cached("stations", LIST_TTL_MS) { CityBusApi.fetchStations() }

    suspend fun route(id: String): BusRoute? = routes().firstOrNull { it.id == id }

    suspend fun routeDirections(id: String): List<RouteDirection> =
        cached("route:$id", ROUTE_TTL_MS) { CityBusApi.fetchRouteDirections(id) }

    suspend fun routeEtas(id: String): Pair<List<StopEta>, Int> =
        cached("eta:$id", ETA_TTL_MS) { CityBusApi.fetchRouteEtas(id) }

    suspend fun stationRoutes(id: String): List<BusRoute> =
        cached("station-routes:$id", STATION_ROUTES_TTL_MS) { CityBusApi.fetchStationRoutes(id) }

    suspend fun stationArrivals(stationId: String): List<StationArrival> {
        val routes = stationRoutes(stationId)
        return cached("station-eta:$stationId", ETA_TTL_MS) { CityBusApi.fetchStationArrivals(stationId, routes) }
    }

    /**
     * 取得收藏項目的即時到站時間。
     *
     * 依站牌分組查詢（同一站的收藏共用一次查詢），回傳以 [BusFavorite.key] 為鍵的到站資料。
     */
    suspend fun favoriteEtas(items: List<BusFavorite>): Map<String, StopEta> {
        if (items.isEmpty()) return emptyMap()
        return coroutineScope {
            items.groupBy { it.stationId }.map { (stationId, group) ->
                async {
                    val arrivals = try {
                        stationArrivals(stationId)
                    } catch (e: Exception) {
                        logError("載入收藏站牌 $stationId 到站資料失敗", e)
                        emptyList<StationArrival>()
                    }
                    arrivals
                        .filter { arrival -> group.any { it.routeId == arrival.routeId && it.goBack == arrival.goBack } }
                        .associate { "${it.routeId}:${it.goBack}:$stationId" to it.eta }
                }
            }.awaitAll().fold(emptyMap<String, StopEta>()) { acc, map -> acc + map }
        }
    }

    /** 依座標找附近站牌（公尺）。 */
    suspend fun nearbyStops(lat: Double, lon: Double, radiusMeters: Double = 800.0): List<Pair<Station, Int>> {
        val stations = stations()
        return stations.mapNotNull { station ->
            val distance = distanceMeters(lat, lon, station.lat, station.lon)
            if (distance <= radiusMeters) station to distance.toInt() else null
        }.sortedBy { it.second }
    }

    /** 以名稱搜尋站牌（「台」與「臺」互通）。 */
    suspend fun searchStops(keyword: String): List<Station> {
        val key = normalize(keyword)
        if (key.isEmpty()) return emptyList()
        val stations = stations()
        val exact = mutableListOf<Station>()
        val partial = mutableListOf<Station>()
        for (station in stations) {
            val name = normalize(station.name)
            when {
                name == key -> exact.add(station)
                key in name || key in normalize(station.town + station.address) -> partial.add(station)
            }
        }
        return exact + partial
    }

    private fun normalize(text: String): String =
        text.trim().lowercase().replace("台", "臺").replace(" ", "")

    /** Haversine 距離（公尺）。 */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = phi2 - phi1
        val dLambda = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) + cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * 6_371_000.0 * asin(min(1.0, sqrt(a)))
    }

    /** 記錄非預期錯誤（不吞掉，方便從 logcat 追）。 */
    fun logError(message: String, error: Throwable) {
        Log.e(TAG, message, error)
    }
}
