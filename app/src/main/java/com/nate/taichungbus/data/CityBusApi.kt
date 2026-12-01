package com.nate.taichungbus.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 台中市公車官網 GraphQL 客戶端。
 *
 * 官網前端（`citybus.taichung.gov.tw`）打的就是這個端點，資料與網頁版一致，
 * 不需要 API Key，也不必經由本機後端。
 */
object CityBusApi {

    private const val TAG = "CityBusApi"
    private const val ENDPOINT = "https://citybus.taichung.gov.tw/ebus/graphql"
    private const val MAX_ATTEMPTS = 3

    /** 站牌到站查詢時，單次請求合併的路線數（過大時官方回應會變慢）。 */
    private const val ROUTES_PER_QUERY = 12

    /** 官方端點對併發敏感，同時最多 3 個請求。 */
    private val semaphore = Semaphore(3)

    /** 送出 GraphQL 查詢並回傳 `data` 區塊。 */
    suspend fun query(query: String): JSONObject = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                return@withContext execute(query)
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "查詢失敗（第 $attempt 次）", e)
                Thread.sleep(400L * attempt)
            }
        }
        throw lastError ?: IOException("查詢失敗")
    }

    private fun execute(query: String): JSONObject {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            setRequestProperty("user-agent", "taichung-bus-android")
            setRequestProperty("referer", "https://citybus.taichung.gov.tw/")
        }
        try {
            connection.outputStream.use { it.write(JSONObject().put("query", query).toString().toByteArray()) }
            val code = connection.responseCode
            if (code >= 400) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(200).orEmpty()
                throw IOException("HTTP $code $body")
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            val payload = JSONObject(text)
            payload.optJSONArray("errors")?.let { Log.w(TAG, "GraphQL errors: ${it.toString().take(300)}") }
            return payload.optJSONObject("data") ?: throw IOException("回應缺少 data")
        } finally {
            connection.disconnect()
        }
    }

    /** 取得全部路線。 */
    suspend fun fetchRoutes(): List<BusRoute> {
        val data = query(
            """{ routes(lang: "zh") { edges { node {
                 id name description departure destination isCycled
               } } } }"""
        )
        return data.edges("routes").mapNotNull { edge ->
            edge.optJSONObject("node")?.let { node ->
                val id = node.optString("id")
                if (id.isEmpty()) {
                    null
                } else {
                    BusRoute(
                        id = id,
                        name = node.optString("name").ifEmpty { id },
                        description = node.optString("description"),
                        departure = node.optString("departure"),
                        destination = node.optString("destination"),
                        isCycled = node.optBoolean("isCycled"),
                    )
                }
            }
        }
    }

    /** 取得全部站牌（約 6,000 筆，含座標）。 */
    suspend fun fetchStations(): List<Station> {
        val data = query(
            """{ stations(lang: "zh") { edges { node {
                 id name lat lon address county town
               } } } }"""
        )
        return data.edges("stations").mapNotNull { edge ->
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val id = node.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            Station(
                id = id,
                name = node.optString("name").ifEmpty { id },
                lat = node.optDouble("lat", 0.0),
                lon = node.optDouble("lon", 0.0),
                address = node.optString("address"),
                town = node.optString("town"),
            )
        }
    }

    /** 取得單一路線的雙向站序。 */
    suspend fun fetchRouteDirections(routeId: String): List<RouteDirection> {
        val id = requireId(routeId)
        val data = query(
            """{ route(xno: $id, lang: "zh") { stations { edges {
                 goBack orderNo node { id name }
               } } } }"""
        )
        val grouped = linkedMapOf<Int, MutableList<RouteStop>>()
        data.optJSONObject("route")?.edges("stations")?.forEach { edge ->
            val node = edge.optJSONObject("node") ?: return@forEach
            val stationId = node.optString("id")
            if (stationId.isEmpty()) return@forEach
            val goBack = edge.optInt("goBack")
            grouped.getOrPut(goBack) { mutableListOf() }.add(
                RouteStop(
                    stationId = stationId,
                    name = node.optString("name"),
                    orderNo = edge.optInt("orderNo"),
                )
            )
        }
        return grouped.toSortedMap().map { (goBack, stops) ->
            val sorted = stops.sortedBy { it.orderNo }
            RouteDirection(
                goBack = goBack,
                label = "${sorted.first().name} → ${sorted.last().name}",
                stops = sorted,
            )
        }
    }

    /** 取得單一路線的即時到站（依站序）與車輛數。 */
    suspend fun fetchRouteEtas(routeId: String): Pair<List<StopEta>, Int> {
        val id = requireId(routeId)
        val data = query(
            """{ route(xno: $id, lang: "zh") {
                 estimateTimes { edges { node {
                   id goBack orderNo comeTime isSuspended isOperationDay
                   etas { etaTime isLast }
                 } } }
                 buses { edges { node { id } } }
               } }"""
        )
        val route = data.optJSONObject("route")
        val etas = (route?.edges("estimateTimes") ?: emptyList()).mapNotNull { edge ->
            parseEta(edge.optJSONObject("node") ?: return@mapNotNull null)
        }.sortedWith(compareBy({ it.goBack }, { it.orderNo }))
        val busCount = route?.edges("buses")?.size ?: 0
        return etas to busCount
    }

    /** 取得單一站牌的路線清單。 */
    suspend fun fetchStationRoutes(stationId: String): List<BusRoute> {
        val id = requireId(stationId)
        val data = query(
            """{ station(id: $id, lang: "zh") {
                 routes { edges { node { id name departure destination } } }
               } }"""
        )
        return data.optJSONObject("station")?.edges("routes")?.mapNotNull { edge ->
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val routeId = node.optString("id")
            if (routeId.isEmpty()) return@mapNotNull null
            BusRoute(
                id = routeId,
                name = node.optString("name").ifEmpty { routeId },
                description = "",
                departure = node.optString("departure"),
                destination = node.optString("destination"),
                isCycled = false,
            )
        } ?: emptyList()
    }

    /**
     * 取得站牌到站板：一次 GraphQL 可合併多條路線（別名欄位），
     * 因此把路線切塊後併發查詢，只留本站牌的到站資料。
     */
    suspend fun fetchStationArrivals(stationId: String, routes: List<BusRoute>): List<StationArrival> {
        val id = requireId(stationId)
        if (routes.isEmpty()) return emptyList()
        val routeById = routes.associateBy { it.id }
        val chunks = routes.chunked(ROUTES_PER_QUERY)
        val collected = coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) { queryChunk(id, chunk) }
            }.awaitAll()
        }.flatten()

        return collected.map { (routeId, eta) ->
            val route = routeById[routeId]
            val toward = if (eta.goBack == 1) route?.destination else route?.departure
            StationArrival(
                routeId = routeId,
                routeName = route?.name ?: routeId,
                goBack = eta.goBack,
                toward = toward?.takeIf { it.isNotEmpty() }?.let { "往 $it" } ?: "",
                eta = eta,
            )
        }.sortedWith(compareBy({ it.eta.firstEta }, { it.eta.comeTime.ifEmpty { "99:99" } }))
    }

    private suspend fun queryChunk(
        stationId: String,
        chunk: List<BusRoute>,
    ): List<Pair<String, StopEta>> = semaphore.withPermit {
        val parts = chunk.mapIndexed { index, route ->
            val routeId = requireId(route.id)
            """r$index: route(xno: $routeId, lang: "zh") { estimateTimes { edges { node {
                 id goBack orderNo comeTime isSuspended isOperationDay
                 etas { etaTime isLast }
               } } } }"""
        }
        val data = query("{ ${parts.joinToString(" ")} }")
        val found = mutableListOf<Pair<String, StopEta>>()
        chunk.forEachIndexed { index, route ->
            data.optJSONObject("r$index")?.edges("estimateTimes")?.forEach { edge ->
                val node = edge.optJSONObject("node") ?: return@forEach
                if (node.optString("id") != stationId) return@forEach
                parseEta(node)?.let { found.add(route.id to it) }
            }
        }
        found
    }

    private fun parseEta(node: JSONObject): StopEta? {
        val stationId = node.optString("id")
        if (stationId.isEmpty()) return null
        val etaArray = node.optJSONArray("etas")
        val minutes = mutableListOf<Int>()
        val lastFlags = mutableListOf<Boolean>()
        if (etaArray != null) {
            for (i in 0 until etaArray.length()) {
                val item = etaArray.optJSONObject(i) ?: continue
                minutes.add(item.optInt("etaTime", 0))
                lastFlags.add(item.optBoolean("isLast"))
            }
        }
        return StopEta(
            stationId = stationId,
            goBack = node.optInt("goBack"),
            orderNo = node.optInt("orderNo"),
            comeTime = node.optString("comeTime"),
            suspended = node.optBoolean("isSuspended"),
            operationDay = node.optBoolean("isOperationDay", true),
            minutes = minutes,
            lastFlags = lastFlags,
        )
    }

    private fun requireId(value: String): String {
        require(value.matches(Regex("[0-9]{1,16}"))) { "ID 格式不正確：$value" }
        return value
    }

    private fun JSONObject.edges(key: String): List<JSONObject> {
        val array: JSONArray? = optJSONObject(key)?.optJSONArray("edges")
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }
}
