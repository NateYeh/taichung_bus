package com.nate.taichungbus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nate.taichungbus.data.StopEta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 距離顯示：`92 m` / `1.2 km`。 */
fun formatDistance(meters: Int): String =
    if (meters < 1000) "$meters m" else String.format(Locale.US, "%.1f km", meters / 1000.0)

/** 目前時間（HH:mm），用於「更新於」。 */
fun nowClock(): String = SimpleDateFormat("HH:mm:ss", Locale.TAIWAN).format(Date())

/** 到站主文字與是否使用警示色。 */
fun etaMainText(eta: StopEta): Pair<String, Boolean> {
    if (eta.suspended) return "停駛" to false
    if (!eta.operationDay) return "今日未營運" to false
    val minutes = eta.minutes.firstOrNull()
    if (minutes != null) {
        return if (minutes <= 1) "進站中" to true else "$minutes 分" to (minutes <= 2)
    }
    if (eta.comeTime.isNotEmpty()) return eta.comeTime to false
    return "未發車" to false
}

/** 到站副文字（下一班／末班車／依班表）。 */
fun etaSubText(eta: StopEta): String {
    if (eta.suspended || !eta.operationDay) return ""
    val minutes = eta.minutes
    if (minutes.isNotEmpty()) {
        val parts = mutableListOf<String>()
        if (eta.isLastBus) parts.add("末班車")
        minutes.getOrNull(1)?.let { next ->
            parts.add(if (next <= 1) "下一班 進站中" else "下一班 $next 分")
        }
        if (parts.isEmpty() && eta.comeTime.isNotEmpty()) return "${eta.comeTime} 到站"
        return parts.joinToString(" · ")
    }
    return if (eta.comeTime.isNotEmpty()) "依班表" else "暫無動態"
}

/** 路線編號徽章。 */
@Composable
fun RouteBadge(name: String, alt: Boolean = false) {
    Box(
        modifier = Modifier
            .widthIn(min = 52.dp)
            .background(
                color = if (alt) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            color = MaterialTheme.colorScheme.surface,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 到站時間區塊（右側對齊）。 */
@Composable
fun EtaBlock(eta: StopEta, modifier: Modifier = Modifier) {
    val (main, soon) = etaMainText(eta)
    val sub = etaSubText(eta)
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Text(
            text = main,
            color = when {
                soon -> SoonColor
                eta.minutes.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.primary
            },
            fontWeight = FontWeight.Bold,
            fontSize = if (eta.minutes.isEmpty()) 14.sp else 20.sp,
            maxLines = 1,
        )
        if (sub.isNotEmpty()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 提示文字。 */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 空狀態。 */
@Composable
fun EmptyText(text: String) {
    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 載入中。 */
@Composable
fun LoadingBox(text: String = "載入中…") {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = text,
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 錯誤訊息列。 */
@Composable
fun ErrorText(message: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
    }
}
