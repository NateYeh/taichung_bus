package com.nate.taichungbus.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nate.taichungbus.data.BusRepository
import com.nate.taichungbus.data.Station
import com.nate.taichungbus.util.LocationHelper
import kotlinx.coroutines.delay

/** 附近站牌（依 GPS）與站牌搜尋。 */
@Composable
fun NearbyScreen(
    refreshTick: Int,
    onOpenStop: (Station) -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(LocationHelper.hasPermission(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var nearby by remember { mutableStateOf<List<Pair<Station, Int>>>(emptyList()) }
    var results by remember { mutableStateOf<List<Station>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("正在定位…") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.any { it }
        if (!granted) hint = "未取得定位權限，請用上方搜尋站牌。"
    }

    LaunchedEffect(Unit) {
        if (!granted) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    LaunchedEffect(refreshTick, granted) {
        if (!granted) {
            hint = "尚未取得定位權限，可直接用上方搜尋。"
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            val location = LocationHelper.currentLocation(context)
            if (location == null) {
                nearby = emptyList()
                hint = "無法取得目前位置，請確認定位已開啟。"
            } else {
                val found = BusRepository.nearbyStops(location.latitude, location.longitude)
                nearby = found
                hint = if (found.isEmpty()) "方圓 800 公尺內沒有站牌。" else "方圓 800 公尺內 ${found.size} 個站牌"
            }
        } catch (e: Exception) {
            BusRepository.logError("載入附近站牌失敗", e)
            error = "載入失敗：${e.message ?: "未知錯誤"}"
        }
        loading = false
    }

    LaunchedEffect(query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        try {
            results = BusRepository.searchStops(keyword)
        } catch (e: Exception) {
            BusRepository.logError("搜尋站牌失敗", e)
            error = "搜尋失敗：${e.message ?: "未知錯誤"}"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text("搜尋站牌或地點（例：臺中車站）") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )

        val searching = query.isNotBlank()
        if (!searching) {
            HintText(
                text = if (loading) "正在定位…" else hint,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else {
            HintText(
                text = if (results.isEmpty()) "查無符合的站牌" else "找到 ${results.size} 個站牌",
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        error?.let { message -> ErrorText(message) }

        if (searching) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(results, key = { it.id }) { station ->
                    StationCard(station = station, distance = null) { onOpenStop(station) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(nearby, key = { it.first.id }) { (station, distance) ->
                    StationCard(station = station, distance = distance) { onOpenStop(station) }
                }
            }
        }
    }
}

/** 站牌卡片。 */
@Composable
private fun StationCard(station: Station, distance: Int?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(station.town, station.address).filter { it.isNotEmpty() }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (distance != null) {
                Text(
                    text = formatDistance(distance),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
