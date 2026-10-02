package com.app.treasuremap.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Bronze,
    onPrimary = Color.White,
    primaryContainer = BronzeContainer,
    onPrimaryContainer = BronzeOnContainer,

    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = TealOnContainer,

    tertiary = Plum,
    onTertiary = Color.White,
    tertiaryContainer = PlumContainer,
    onTertiaryContainer = PlumOnContainer,

    background = Parchment,
    onBackground = Ink,
    surface = Parchment,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = SandInk,

    // 底部导航栏、卡片默认取这几个槽位，不定义会退回 Material 默认的紫灰
    surfaceContainerLowest = SurfaceLowest,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceMid,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,

    outline = OutlineWarm,
    outlineVariant = OutlineWarmVariant,

    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorOnContainer,
)

private val DarkColors = darkColorScheme(
    primary = BronzeDark,
    onPrimary = Color(0xFF4A2800),
    primaryContainer = BronzeContainerDark,
    onPrimaryContainer = BronzeOnContainerDark,

    secondary = TealDark,
    onSecondary = Color(0xFF003734),
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = TealOnContainerDark,

    tertiary = PlumDark,
    onTertiary = Color(0xFF381E72),
    tertiaryContainer = PlumContainerDark,
    onTertiaryContainer = PlumOnContainerDark,

    background = Night,
    onBackground = NightInk,
    surface = Night,
    onSurface = NightInk,
    surfaceVariant = SandDark,
    onSurfaceVariant = SandInkDark,

    surfaceContainerLowest = SurfaceLowestDark,
    surfaceContainerLow = SurfaceLowDark,
    surfaceContainer = SurfaceMidDark,
    surfaceContainerHigh = SurfaceHighDark,
    surfaceContainerHighest = SurfaceHighestDark,

    outline = OutlineDark,
    outlineVariant = OutlineDarkVariant,

    error = ErrorRedDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorOnContainerDark,
)

/** 卡片一律用大圆角，配合羊皮纸底色更像"图鉴卡片" */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 应用主题。不使用 Android 12+ 动态取色，否则壁纸色会覆盖上面的品牌配色 */
@Composable
fun TreasureMapTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
