package com.nate.taichungbus.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** 品牌色：台中市公車識別用的深綠。 */
val BrandGreen = Color(0xFF0F766E)
private val BrandGreenLight = Color(0xFFCCFBF1)
private val BrandGreenDark = Color(0xFF134E4A)
private val SoonRed = Color(0xFFDC2626)

/** 到站時間（2 分內）使用警示紅。 */
val SoonColor: Color = SoonRed

/** Android 12 以上採用系統動態取色，其餘沿用品牌綠。 */
@Composable
fun TaichungBusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> darkColorScheme(
            primary = BrandGreenLight,
            onPrimary = Color(0xFF00201C),
            primaryContainer = BrandGreenDark,
            onPrimaryContainer = BrandGreenLight,
            background = Color(0xFF101614),
            surface = Color(0xFF101614),
        )

        else -> lightColorScheme(
            primary = BrandGreen,
            onPrimary = Color.White,
            primaryContainer = BrandGreenLight,
            onPrimaryContainer = Color(0xFF00201C),
            background = Color(0xFFF6F7F8),
            surface = Color(0xFFF6F7F8),
        )
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
