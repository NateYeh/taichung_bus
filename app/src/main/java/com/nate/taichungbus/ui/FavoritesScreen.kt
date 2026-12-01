package com.nate.taichungbus.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nate.taichungbus.data.BusFavorite
import com.nate.taichungbus.data.BusRepository
import com.nate.taichungbus.data.FavStore
import com.nate.taichungbus.data.FavoriteList
import com.nate.taichungbus.data.StopEta
import kotlinx.coroutines.delay

/**
 * 收藏頁：自訂列表（可新增／改名／刪除），每列顯示「路線在該站幾分鐘後到」。
 *
 * 倒數每次重新查詢（15 秒一輪），不儲存分鐘數。
 */
@Composable
fun FavoritesScreen(
    refreshTick: Int,
    onOpen: (BusFavorite) -> Unit,
) {
    val lists = FavStore.lists
    val active = FavStore.active

    var etas by remember { mutableStateOf<Map<String, StopEta>>(emptyMap()) }
    var updatedAt by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FavoriteList?>(null) }
    var moveTarget by remember { mutableStateOf<BusFavorite?>(null) }

    val activeItems = active?.items.orEmpty()

    LaunchedEffect(active?.id, activeItems.map { it.key }, refreshTick) {
        while (true) {
            if (activeItems.isEmpty()) {
                etas = emptyMap()
                updatedAt = ""
                error = null
            } else {
                try {
                    etas = BusRepository.favoriteEtas(activeItems)
                    updatedAt = nowClock()
                    error = null
                } catch (e: Exception) {
                    BusRepository.logError("載入收藏到站時間失敗", e)
                    error = "更新失敗：${e.message ?: "未知錯誤"}"
                }
            }
            delay(15_000)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(lists, key = { it.id }) { list ->
                FilterChip(
                    selected = list.id == active?.id,
                    onClick = { FavStore.setActive(list.id) },
                    label = { Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
            item {
                AssistChip(
                    onClick = { showCreateDialog = true },
                    label = { Text("新列表") },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildString {
                    append(active?.name ?: "收藏")
                    append(" · ")
                    append(if (activeItems.isEmpty()) "尚無項目" else "${activeItems.size} 項")
                    if (updatedAt.isNotEmpty()) append(" · 更新於 $updatedAt")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (activeItems.isNotEmpty()) {
                TextButton(onClick = { editing = !editing }) {
                    Text(if (editing) "完成" else "編輯")
                }
            }
            ListMenu(
                list = active,
                canDelete = lists.size > 1,
                onRename = { renameTarget = it },
                onDelete = { active?.let { FavStore.deleteList(it.id) } },
            )
        }

        error?.let { message -> ErrorText(message) }

        if (activeItems.isEmpty()) {
            EmptyText("在路線頁或站牌頁點 ☆，就會把「路線 × 站牌」加進「${active?.name ?: "收藏"}」。")
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(activeItems, key = { it.key }) { item ->
                FavoriteCard(
                    item = item,
                    eta = etas[item.key],
                    editing = editing,
                    lists = lists,
                    onOpen = { onOpen(item) },
                    onMoveUp = { FavStore.moveWithin(item, -1) },
                    onMoveDown = { FavStore.moveWithin(item, 1) },
                    onMoveToList = { moveTarget = item },
                    onDelete = { FavStore.removeItem(item) },
                )
            }
        }
    }

    if (showCreateDialog) {
        NameDialog(
            title = "新增列表",
            initial = "",
            confirmText = "建立",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                FavStore.createList(name)
                showCreateDialog = false
            },
        )
    }

    renameTarget?.let { target ->
        NameDialog(
            title = "重新命名列表",
            initial = target.name,
            confirmText = "儲存",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                FavStore.renameList(target.id, name)
                renameTarget = null
            },
        )
    }

    moveTarget?.let { item ->
        val others = lists.filter { list -> list.items.none { it.key == item.key } }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("移到其他列表") },
            text = {
                if (others.isEmpty()) {
                    Text("目前只有「${FavStore.active?.name ?: ""}」一個列表，先新增其他列表吧。")
                } else {
                    Column {
                        others.forEach { list ->
                            TextButton(
                                onClick = {
                                    FavStore.moveItem(item, list.id)
                                    moveTarget = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("${list.name}（${list.items.size} 項）")
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { moveTarget = null }) { Text("取消") }
            },
        )
    }
}

/** 單一收藏列。 */
@Composable
private fun FavoriteCard(
    item: BusFavorite,
    eta: StopEta?,
    editing: Boolean,
    lists: List<FavoriteList>,
    onOpen: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToList: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        onClick = { if (!editing) onOpen() },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RouteBadge(item.routeName, alt = item.goBack == 2)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    text = item.stationName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.toward.ifEmpty { if (item.goBack == 1) "去程" else "返程" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                eta != null -> EtaBlock(eta)
                else -> Text(
                    text = "—",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (editing) {
                IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移")
                }
                IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移")
                }
            } else {
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("移到其他列表") },
                            enabled = lists.size > 1,
                            onClick = {
                                menuOpen = false
                                onMoveToList()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("移除收藏") },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 列表名稱輸入對話框。 */
@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("列表名稱") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 目前列表的改名／刪除選單。 */
@Composable
private fun ListMenu(
    list: FavoriteList?,
    canDelete: Boolean,
    onRename: (FavoriteList) -> Unit,
    onDelete: () -> Unit,
) {
    if (list == null) return
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.MoreVert, contentDescription = "列表設定")
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = { Text("重新命名") },
            onClick = {
                open = false
                onRename(list)
            },
        )
        DropdownMenuItem(
            text = { Text("刪除列表") },
            enabled = canDelete,
            onClick = {
                open = false
                onDelete()
            },
        )
    }
}
