package com.nate.taichungbus.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.nate.taichungbus.data.FavStore
import com.nate.taichungbus.data.StationArrival
import kotlinx.coroutines.delay

/** 站牌到站板：列出所有經過路線，每 15 秒自動更新。 */
@Composable
fun StopScreen(
    target: DetailTarget.Stop,
    onBack: () -> Unit,
    onOpenRoute: (routeId: String, routeName: String, goBack: Int) -> Unit,
) {
    val context = LocalContext.current
    var arrivals by remember(target.id) { mutableStateOf<List<StationArrival>?>(null) }
    var updatedAt by remember(target.id) { mutableStateOf("") }
    var error by remember(target.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(target.id) {
        while (true) {
            try {
                arrivals = BusRepository.stationArrivals(target.id)
                updatedAt = nowClock()
                error = null
            } catch (e: Exception) {
                BusRepository.logError("載入站牌 ${target.id} 到站資料失敗", e)
                error = "載入失敗：${e.message ?: "未知錯誤"}"
            }
            delay(15_000)
        }
    }

    DetailScaffold(
        title = target.name,
        subtitle = if (updatedAt.isEmpty()) "到站時間" else "更新於 $updatedAt · 每 15 秒更新",
        onBack = onBack,
    ) {
        val list = arrivals
        when {
            error != null && list == null -> ErrorText(error!!)
            list == null -> LoadingBox("正在取得到站時間…")
            list.isEmpty() -> EmptyText("此站牌目前沒有路線資料。")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column {
                            list.forEachIndexed { index, arrival ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onOpenRoute(arrival.routeId, arrival.routeName, arrival.goBack)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RouteBadge(arrival.routeName, alt = arrival.goBack == 2)
                                    Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(
                                            text = arrival.toward,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    EtaBlock(arrival.eta)
                                    val favorite = BusFavorite(
                                        routeId = arrival.routeId,
                                        routeName = arrival.routeName,
                                        goBack = arrival.goBack,
                                        toward = arrival.toward,
                                        stationId = target.id,
                                        stationName = target.name,
                                    )
                                    val saved = FavStore.containsInActive(favorite.key)
                                    IconButton(
                                        onClick = {
                                            val added = FavStore.toggleInActive(favorite)
                                            val listName = FavStore.active?.name.orEmpty()
                                            val message = if (added) "已加入「$listName」" else "已移除收藏"
                                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (saved) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = if (saved) "移除收藏" else "加入收藏",
                                            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (index != list.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
                item {
                    Text(
                        text = "資料來源：台中市公車即時動態（citybus.taichung.gov.tw）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}
