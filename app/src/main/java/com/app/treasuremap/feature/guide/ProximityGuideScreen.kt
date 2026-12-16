package com.app.treasuremap.feature.guide

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.core.util.formatDistance
import com.app.treasuremap.core.util.haversineMeters
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** 定位回调节奏：2 秒一次，跟得上步行速度，又不至于太耗电 */
private const val LOCATION_INTERVAL_MS = 2000L

/** 首次定位的等待上限；超时就把界面从"定位中"切到可重试状态 */
private const val FIRST_FIX_TIMEOUT_MS = 15_000L

private val NEAR_PATTERN = longArrayOf(0, 120, 90, 120)
private val TOUCH_PATTERN = longArrayOf(0, 200, 100, 200, 100, 320)

/**
 * 寻宝指引：持续定位，实时给出到宝藏的距离与方向。
 *
 * 箭头指向"宝藏相对手机正前方"的角度，手机转箭头跟着转；
 * 设备没有方向传感器时退回正北朝上，并在界面上说明。
 * 进到 50 米震动一次，进到 10 米再震一次，离开 65 米后才重新武装。
 */
@Composable
fun ProximityGuideScreen(deps: AppDependencies, treasureId: String) {
    val context = LocalContext.current

    var treasure by remember(treasureId) { mutableStateOf<Treasure?>(null) }
    var loaded by remember(treasureId) { mutableStateOf(false) }
    var position by remember { mutableStateOf<GeoPoint?>(null) }
    var locating by remember { mutableStateOf(true) }
    var interrupted by remember { mutableStateOf(false) }
    var permissionGranted by remember { mutableStateOf(false) }
    var locateTick by remember { mutableIntStateOf(0) }

    var nearAlerted by remember { mutableStateOf(false) }
    var touchAlerted by remember { mutableStateOf(false) }

    val azimuth = rememberDeviceAzimuth()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionGranted = result.values.any { it }
        if (permissionGranted) locateTick++
    }

    LaunchedEffect(treasureId) {
        treasure = runCatching { deps.treasureRepository.getById(treasureId) }.getOrNull()
        loaded = true
        permissionGranted = guideLocationGranted(context)
        if (!permissionGranted) permissionLauncher.launch(GUIDE_LOCATION_PERMISSIONS)
    }

    LaunchedEffect(permissionGranted, locateTick) {
        if (!permissionGranted) {
            locating = false
            return@LaunchedEffect
        }
        locating = position == null
        interrupted = false

        // 没有超时看门狗的话，定位一直不出结果时会永远停在"定位中"，
        // 而这条路径在模拟器上必然发生（高德没有 x86_64 原生库）
        var gotFix = false
        coroutineScope {
            val watchdog = launch {
                delay(FIRST_FIX_TIMEOUT_MS)
                if (!gotFix) {
                    locating = false
                    interrupted = true
                }
            }

            deps.locationProvider.locationUpdates(LOCATION_INTERVAL_MS)
                .catch { interrupted = true }
                .collect { point ->
                    gotFix = true
                    position = point
                    locating = false
                    watchdog.cancel()
                }
        }

        // 流正常结束却一个点都没给过：权限被收回，或定位客户端起不来
        if (!gotFix) {
            locating = false
            interrupted = true
        }
    }

    val target = treasure
    val here = position
    val distance = if (target != null && here != null) haversineMeters(here, target.point) else null
    val bearing = if (target != null && here != null) bearingDegrees(here, target.point) else null
    val deviceAzimuth = azimuth.value
    val arrowDegrees = when {
        bearing == null -> 0f
        deviceAzimuth == null -> bearing.toFloat()
        else -> normalizeDegrees(bearing - deviceAzimuth).toFloat()
    }

    LaunchedEffect(distance) {
        val d = distance ?: return@LaunchedEffect
        when {
            d <= TOUCH_RADIUS_M -> {
                if (!touchAlerted) {
                    vibrate(context, TOUCH_PATTERN)
                    touchAlerted = true
                }
                nearAlerted = true
            }

            d <= NEAR_RADIUS_M -> {
                if (!nearAlerted) {
                    vibrate(context, NEAR_PATTERN)
                    nearAlerted = true
                }
            }

            d > NEAR_RADIUS_M + REARM_MARGIN_M -> {
                nearAlerted = false
                touchAlerted = false
            }
        }
    }

    if (!loaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "加载中…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    if (target == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "🕳️", fontSize = 40.sp)
            Spacer(Modifier.height(14.dp))
            Text(text = "没有找到这个宝藏，它可能已被删除", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(18.dp))
            OutlinedButton(onClick = { deps.navigator.back() }) { Text("返回") }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { deps.navigator.back() }) { Text("←") }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "寻宝指引",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (deviceAzimuth == null) {
                        "箭头按正北朝上显示"
                    } else {
                        "箭头指向宝藏，跟着手机朝向转"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                CompassDial(
                    relativeDegrees = arrowDegrees,
                    hot = distance != null && distance <= NEAR_RADIUS_M,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = distance?.let { formatDistance(it) } ?: "--",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = bearing?.let { "方位 ${it.toInt()}°" }
                    ?: if (locating) "定位中…" else "暂无位置",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = statusText(distance, locating, interrupted, permissionGranted),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (distance != null && distance <= NEAR_RADIUS_M) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )

            Spacer(Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "🎁", fontSize = 18.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "第 ${target.ordinalInSpot} 次宝藏",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (target.status == TreasureStatus.FOUND) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "· 已被找到",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = target.message,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 20.dp),
        ) {
            OutlinedButton(
                onClick = {
                    if (guideLocationGranted(context)) {
                        permissionGranted = true
                        locateTick++
                    } else {
                        permissionLauncher.launch(GUIDE_LOCATION_PERMISSIONS)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(if (locating) "定位中…" else "重新定位")
            }
        }
    }
}

private fun statusText(
    distance: Double?,
    locating: Boolean,
    interrupted: Boolean,
    permissionGranted: Boolean,
): String = when {
    distance == null && !permissionGranted -> "没有定位权限，给不出方向"
    distance == null && interrupted -> "还没拿到定位，点下面的「重新定位」再试"
    distance == null && locating -> "正在获取你的位置…"
    distance == null -> "暂时拿不到位置"
    distance <= TOUCH_RADIUS_M -> "就在脚下！低头仔细找找"
    distance <= NEAR_RADIUS_M -> "很近了，宝藏就在附近"
    distance <= 200.0 -> "顺着箭头方向走过去"
    else -> "还有一段路，跟着箭头走"
}

/**
 * 罗盘：外圈固定，箭头按 [relativeDegrees] 旋转。
 *
 * 顶部小三角代表"手机正前方"，所以屏幕正上方不等于正北 —— 这正是它能指路的前提。
 */
@Composable
private fun CompassDial(
    relativeDegrees: Float,
    hot: Boolean,
    modifier: Modifier = Modifier,
) {
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val accent = if (hot) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val faceColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f * 0.88f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(color = faceColor, radius = radius, center = center)
        drawCircle(
            color = ringColor,
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )

        for (i in 0 until 12) {
            val angle = Math.toRadians(i * 30.0)
            val major = i % 3 == 0
            val innerRadius = radius - (if (major) 14.dp.toPx() else 8.dp.toPx())
            drawLine(
                color = ringColor,
                start = Offset(
                    center.x + (innerRadius * sin(angle)).toFloat(),
                    center.y - (innerRadius * cos(angle)).toFloat(),
                ),
                end = Offset(
                    center.x + (radius * sin(angle)).toFloat(),
                    center.y - (radius * cos(angle)).toFloat(),
                ),
                strokeWidth = if (major) 3f else 1.5f,
            )
        }

        val forwardMarker = Path().apply {
            moveTo(center.x, center.y - radius - 3.dp.toPx())
            lineTo(center.x - 9.dp.toPx(), center.y - radius + 12.dp.toPx())
            lineTo(center.x + 9.dp.toPx(), center.y - radius + 12.dp.toPx())
            close()
        }
        drawPath(forwardMarker, color = accent.copy(alpha = 0.5f))

        rotate(degrees = relativeDegrees, pivot = center) {
            val length = radius * 0.62f
            val head = radius * 0.17f
            val arrow = Path().apply {
                moveTo(center.x, center.y - length)
                lineTo(center.x - head, center.y - length + head * 1.7f)
                lineTo(center.x - head * 0.42f, center.y - length + head * 1.35f)
                lineTo(center.x - head * 0.42f, center.y + length * 0.34f)
                lineTo(center.x + head * 0.42f, center.y + length * 0.34f)
                lineTo(center.x + head * 0.42f, center.y - length + head * 1.35f)
                lineTo(center.x + head, center.y - length + head * 1.7f)
                close()
            }
            drawPath(arrow, color = accent)
        }

        drawCircle(color = accent, radius = 7.dp.toPx(), center = center)
        drawCircle(color = faceColor, radius = 3.dp.toPx(), center = center)
    }
}
