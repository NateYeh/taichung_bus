package com.nate.taichungbus.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nate.taichungbus.data.BusFavorite
import com.nate.taichungbus.data.BusRepository
import com.nate.taichungbus.data.BusRoute
import com.nate.taichungbus.data.FavStore
import com.nate.taichungbus.data.RouteDirection
import com.nate.taichungbus.data.Station
import com.nate.taichungbus.data.StopEta
import kotlinx.coroutines.delay

/** 路線詳情：去程／返程切換、逐站到站時間，每 20 秒自動更新。 */
@Composable
fun RouteScreen(
    target: DetailTarget.Route,
    onBack: () -> Unit,
    onOpenStop: (Station) -> Unit,
) {
    val context = LocalContext.current
    var route by remember(target.id) { mutableStateOf<BusRoute?>(null) }
    var directions by remember(target.id) { mutableStateOf<List<RouteDirection>>(emptyList()) }
    var etas by remember(target.id) { mutableStateOf<Map<String, StopEta>>(emptyMap()) }
    var busCount by remember(target.id) { mutableIntStateOf(0) }
    var goBack by remember(target.id) { mutableIntStateOf(target.goBack ?: 1) }
    var updatedAt by remember(target.id) { mutableStateOf("") }
    var error by remember(target.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(target.id) {
        try {
            route = BusRepository.route(target.id)
            directions = BusRepository.routeDirections(target.id)
            goBack = directions.firstOrNull { it.goBack == target.goBack }?.goBack
                ?: directions.firstOrNull()?.goBack
                ?: 1
        } catch (e: Exception) {
            BusRepository.logError("載入路線 ${target.id} 站序失敗", e)
            error = "載入路線失敗：${e.message ?: "未知錯誤"}"
        }
    }

    LaunchedEffect(target.id) {
        while (true) {
            try {
                val (stops, buses) = BusRepository.routeEtas(target.id)
                etas = stops.associateBy { "${it.goBack}:${it.orderNo}" }
                busCount = buses
                updatedAt = nowClock()
                error = null
            } catch (e: Exception) {
                BusRepository.logError("載入路線 ${target.id} 到站資料失敗", e)
                error = "載入到站資料失敗：${e.message ?: "未知錯誤"}"
            }
            delay(20_000)
        }
    }

    val direction = directions.firstOrNull { it.goBack == goBack } ?: directions.firstOrNull()
    val title = route?.let { listOf(it.name, it.description).filter { part -> part.isNotEmpty() }.joinToString(" ") }
        ?: target.name
    val subtitle = buildList {
        if (route?.isCycled == true) add("循環線")
        if (busCount > 0) add("$busCount 輛車在線")
        if (updatedAt.isNotEmpty()) add("更新於 $updatedAt")
    }.joinToString(" · ").ifEmpty { "路線站序" }

    DetailScaffold(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
    ) {
        error?.let { message -> ErrorText(message) }

        if (direction == null) {
            LoadingBox("正在取得路線站序…")
            return@DetailScaffold
        }

        val listState = rememberLazyListState()
        LaunchedEffect(direction, target.highlightStationId) {
            val index = target.highlightStationId?.let { id ->
                direction.stops.indexOfFirst { it.stationId == id }
            } ?: -1
            if (index > 2) listState.animateScrollToItem(index)
        }

        Column(modifier = Modifier.fillMaxSize()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(directions, key = { it.goBack }) { item ->
                    FilterChip(
                        selected = item.goBack == direction.goBack,
                        onClick = { goBack = item.goBack },
                        label = {
                            Text(
                                text = item.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column {
                            direction.stops.forEachIndexed { index, stop ->
                                val eta = etas["${direction.goBack}:${stop.orderNo}"]
                                val highlighted = stop.stationId == target.highlightStationId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (highlighted) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                androidx.compose.ui.graphics.Color.Transparent
                                            }
                                        )
                                        .clickable {
                                            onOpenStop(Station(stop.stationId, stop.name, 0.0, 0.0))
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier.padding(end = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = stop.name,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (eta == null) {
                                        Text(
                                            text = "—",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        EtaBlock(eta, modifier = Modifier.padding(start = 8.dp))
                                    }
                                    val favorite = BusFavorite(
                                        routeId = target.id,
                                        routeName = route?.name ?: target.name,
                                        goBack = direction.goBack,
                                        toward = direction.stops.lastOrNull()?.let { "往 ${it.name}" }.orEmpty(),
                                        stationId = stop.stationId,
                                        stationName = stop.name,
                                    )
                                    val saved = FavStore.containsInActive(favorite.key)
                                    IconButton(
                                        onClick = {
                                            val added = FavStore.toggleInActive(favorite)
                                            val listName = FavStore.active?.name.orEmpty()
                                            val message = if (added) "已加入「$listName」" else "已移除收藏"
                                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (saved) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = if (saved) "移除收藏" else "加入收藏",
                                            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (index != direction.stops.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
