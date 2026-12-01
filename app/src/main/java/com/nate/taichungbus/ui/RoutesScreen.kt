package com.nate.taichungbus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nate.taichungbus.data.BusRepository
import com.nate.taichungbus.data.BusRoute

/** 路線清單與搜尋。 */
@Composable
fun RoutesScreen(
    refreshTick: Int,
    onOpenRoute: (BusRoute) -> Unit,
) {
    var routes by remember { mutableStateOf<List<BusRoute>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refreshTick) {
        loading = true
        error = null
        try {
            routes = BusRepository.routes()
        } catch (e: Exception) {
            BusRepository.logError("載入路線失敗", e)
            error = "載入路線失敗：${e.message ?: "未知錯誤"}"
        }
        loading = false
    }

    val matched = remember(routes, query) {
        val key = normalize(query)
        if (key.isEmpty()) routes else routes.filter { normalize(it.name + it.description).contains(key) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text("搜尋路線（例：300、300 靜宜）") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )

        HintText(
            text = when {
                loading -> "載入路線…"
                query.isBlank() -> "共 ${routes.size} 條路線"
                else -> "符合 ${matched.size} 條路線"
            },
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        error?.let { message -> ErrorText(message) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(matched, key = { it.id }) { route ->
                Card(
                    onClick = { onOpenRoute(route) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RouteBadge(route.name)
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                text = route.description.ifEmpty { "${route.departure} - ${route.destination}" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (route.isCycled) {
                                Text(
                                    text = "循環線",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun normalize(text: String): String =
    text.trim().lowercase().replace("台", "臺").replace(" ", "")
