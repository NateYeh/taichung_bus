package com.nate.taichungbus.data

/** 路線基本資料。 */
data class BusRoute(
    val id: String,
    val name: String,
    val description: String,
    val departure: String,
    val destination: String,
    val isCycled: Boolean,
)

/** 站牌（含座標，用於附近站牌與搜尋）。 */
data class Station(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val address: String = "",
    val town: String = "",
)

/** 路線上的站序項目。 */
data class RouteStop(
    val stationId: String,
    val name: String,
    val orderNo: Int,
)

/** 單一方向（去程／返程）的站序。 */
data class RouteDirection(
    val goBack: Int,
    val label: String,
    val stops: List<RouteStop>,
)

/** 即時到站資訊（一個站牌一個方向一筆）。 */
data class StopEta(
    val stationId: String,
    val goBack: Int,
    val orderNo: Int,
    val comeTime: String = "",
    val suspended: Boolean = false,
    val operationDay: Boolean = true,
    val minutes: List<Int> = emptyList(),
    val lastFlags: List<Boolean> = emptyList(),
) {
    /** 第一班車的等待分鐘數；沒有即時資料時回傳 [NO_ETA]。 */
    val firstEta: Int get() = minutes.firstOrNull() ?: NO_ETA

    /** 是否為末班車。 */
    val isLastBus: Boolean get() = lastFlags.firstOrNull() == true

    companion object {
        /** 無即時資料時的排序值。 */
        const val NO_ETA: Int = 9999
    }
}

/** 站牌到站板的一列（路線 × 方向）。 */
data class StationArrival(
    val routeId: String,
    val routeName: String,
    val goBack: Int,
    val toward: String,
    val eta: StopEta,
)
