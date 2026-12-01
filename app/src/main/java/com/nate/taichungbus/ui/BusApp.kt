package com.nate.taichungbus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.nate.taichungbus.data.FavStore
import com.nate.taichungbus.data.Station

/** 詳情頁目標（站牌或路線），以堆疊方式支援「站牌 → 路線 → 站牌」的來回。 */
sealed interface DetailTarget {
    data class Stop(val id: String, val name: String) : DetailTarget

    data class Route(
        val id: String,
        val name: String,
        val goBack: Int? = null,
        val highlightStationId: String? = null,
    ) : DetailTarget
}

/** App 根層：三個分頁＋詳情堆疊。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusApp() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { FavStore.init(context) }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<DetailTarget>() }

    if (stack.isNotEmpty()) {
        DetailHost(stack)
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("台中公車", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "重新整理")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            val titles = listOf("附近", "路線", "收藏")
            NavigationBar {
                titles.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {
                            Icon(
                                imageVector = when (index) {
                                    0 -> Icons.Default.Place
                                    1 -> Icons.Default.DirectionsBus
                                    else -> if (tab == 2) Icons.Default.Star else Icons.Outlined.StarOutline
                                },
                                contentDescription = title,
                            )
                        },
                        label = { Text(title) },
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> NearbyScreen(
                    refreshTick = refreshTick,
                    onOpenStop = { station ->
                        stack.add(DetailTarget.Stop(station.id, station.name))
                    },
                )

                1 -> RoutesScreen(
                    refreshTick = refreshTick,
                    onOpenRoute = { route ->
                        stack.add(DetailTarget.Route(route.id, route.name))
                    },
                )

                else -> FavoritesScreen(
                    refreshTick = refreshTick,
                    onOpen = { item ->
                        // 收藏項目是「路線 × 站牌」，直接開該路線並標出該站
                        stack.add(
                            DetailTarget.Route(
                                id = item.routeId,
                                name = item.routeName,
                                goBack = item.goBack,
                                highlightStationId = item.stationId,
                            )
                        )
                    },
                )
            }
        }
    }
}

/** 詳情頁堆疊：目前只看最上層，返回鍵逐層退出。 */
@Composable
private fun DetailHost(stack: MutableList<DetailTarget>) {
    val current = stack.lastOrNull() ?: return
    BackHandler { stack.removeAt(stack.lastIndex) }

    fun push(target: DetailTarget) {
        stack.add(target)
    }

    when (current) {
        is DetailTarget.Stop -> StopScreen(
            target = current,
            onBack = { stack.removeAt(stack.lastIndex) },
            onOpenRoute = { routeId, routeName, goBack ->
                push(DetailTarget.Route(routeId, routeName, goBack, current.id))
            },
        )

        is DetailTarget.Route -> RouteScreen(
            target = current,
            onBack = { stack.removeAt(stack.lastIndex) },
            onOpenStop = { station: Station ->
                push(DetailTarget.Stop(station.id, station.name))
            },
        )
    }
}

/** 詳情頁共用外框：返回、標題、副標。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.primary,
        titleContentColor = Color.White,
        navigationIconContentColor = Color.White,
        actionIconContentColor = Color.White,
    )
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                colors = colors,
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) { content() }
    }
}
