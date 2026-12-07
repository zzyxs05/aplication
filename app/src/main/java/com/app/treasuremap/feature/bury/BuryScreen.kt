package com.app.treasuremap.feature.bury

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.ui.components.SectionTitle

/**
 * 埋宝藏页：定位 → 拍照 → 留言 → 匿名开关 → 保存。
 *
 * 带 [initialPoint] 进入时是"再埋一个"：初始坐标锁定为该点且不重新定位，
 * 一次定位漂移就可能超过同一地点判定半径，让第 n 次记到新地点上。
 */
@Composable
fun BuryScreen(
    deps: AppDependencies,
    initialPoint: GeoPoint?,
) {
    val vm = remember(initialPoint) { BuryViewModel(deps, initialPoint) }
    val state by vm.state.collectAsState()

    val context = LocalContext.current

    // 权限申请必须在页面这一层注册：晚于 Activity STARTED 就注册不上了
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) {
            vm.refreshLocation()
        } else {
            vm.openMapPicker()
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) vm.takePhoto()
    }

    // 首次进入就取一次定位：有权限直接取，没权限弹系统授权，而不是让用户先点一次「重新定位」
    LaunchedEffect(Unit) {
        if (initialPoint == null) {
            if (BuryPermissions.locationGranted(context)) {
                vm.refreshLocation()
            } else {
                locationLauncher.launch(BuryPermissions.LOCATION)
            }
        }
    }

    when (val submit = state.submit) {
        is SubmitState.Success -> BurySuccess(
            ordinal = submit.ordinal,
            onFindTreasure = { deps.navigator.toFindList() },
            onHome = { deps.navigator.toHome() },
        )

        else -> {
            BuryForm(
                state = state,
                initialPoint = initialPoint,
                onBack = { deps.navigator.back() },
                onLocate = {
                    if (BuryPermissions.locationGranted(context)) {
                        vm.refreshLocation()
                    } else {
                        locationLauncher.launch(BuryPermissions.LOCATION)
                    }
                },
                onTakePhoto = {
                    if (BuryPermissions.cameraGranted(context)) {
                        vm.takePhoto()
                    } else {
                        cameraLauncher.launch(BuryPermissions.CAMERA)
                    }
                },
                vm = vm,
            )

            if (state.picker == MapPickerState.ACTIVE) {
                MapPickerWindow(
                    initialCenter = state.mapCenter ?: state.point,
                    onConfirm = vm::confirmMapPoint,
                    onCancel = vm::closeMapPicker,
                )
            }

            if (state.nearby.isNotEmpty()) {
                NearbyHintDialog(
                    nearby = state.nearby,
                    onSameSpot = vm::confirmSameSpot,
                    onNotSameSpot = vm::dismissNearbyHint,
                )
            }

            if (submit is SubmitState.Failed) {
                AlertDialog(
                    onDismissRequest = vm::dismissError,
                    title = { Text("还差一步") },
                    text = { Text(submit.reason) },
                    confirmButton = {
                        TextButton(onClick = vm::dismissError) { Text("好") }
                    },
                )
            }
        }
    }
}

/**
 * 选点地图单独开一个全屏窗口。
 *
 * 地图是 SurfaceView，放进滚动列表会与滚动裁剪打架；
 * 独立窗口顺便给到返回键与焦点处理。
 */
@Composable
private fun MapPickerWindow(
    initialCenter: GeoPoint?,
    onConfirm: (GeoPoint) -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            BuryMapPicker(
                initialCenter = initialCenter,
                onConfirm = onConfirm,
                onCancel = onCancel,
            )
        }
    }
}

@Composable
private fun BuryForm(
    state: BuryUiState,
    initialPoint: GeoPoint?,
    onBack: () -> Unit,
    onLocate: () -> Unit,
    onTakePhoto: () -> Unit,
    vm: BuryViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("←") }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (initialPoint != null) "再埋一个" else "埋一个宝藏",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (initialPoint != null) {
                        "沿用原宝藏坐标，仍是同一个地点的下一次埋藏"
                    } else {
                        "留下定位和一张照片，还能给下一位藏一句线索"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            PointSection(state, vm, onLocate)

            Spacer(Modifier.height(24.dp))
            NameSection(state, vm)

            Spacer(Modifier.height(24.dp))
            PhotoSection(state, vm, onTakePhoto)

            Spacer(Modifier.height(24.dp))
            MessageSection(state, vm)

            Spacer(Modifier.height(24.dp))
            ClueSection(state, vm)

            Spacer(Modifier.height(24.dp))
            AnonymousSection(state, vm)

            Spacer(Modifier.height(16.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Button(
                enabled = state.canSubmit,
                onClick = vm::requestBury,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = if (state.submit == SubmitState.Submitting) "保存中…" else "埋下这个宝藏",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PointSection(state: BuryUiState, vm: BuryViewModel, onLocate: () -> Unit) {
    SectionTitle(text = "埋藏地点")

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "📍", fontSize = 24.sp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.point?.let { formatPoint(it) } ?: "尚未取得坐标",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = pointSourceLabel(state),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = !state.locating,
                    onClick = onLocate,
                ) {
                    Text(if (state.locating) "定位中…" else "重新定位")
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(onClick = vm::openMapPicker) {
                    Text("🗺️ 在地图上选点")
                }
            }
        }
    }
}

@Composable
private fun NameSection(state: BuryUiState, vm: BuryViewModel) {
    SectionTitle(text = "宝藏名字")

    OutlinedTextField(
        value = state.name,
        onValueChange = vm::onNameChange,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        label = { Text("给宝藏起个名字") },
        singleLine = true,
        supportingText = {
            Text("${state.name.length}/$NAME_MAX_LENGTH")
        },
    )
}

@Composable
private fun PhotoSection(state: BuryUiState, vm: BuryViewModel, onTakePhoto: () -> Unit) {
    SectionTitle(text = "照片（最多 $MAX_PHOTOS 张）")

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (state.photoRefs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "🖼️", fontSize = 38.sp)
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(state.photoRefs) { index, _ ->
                        Box {
                            vm.imageUri(index)?.let { PhotoPreview(uri = it, modifier = Modifier.width(140.dp)) }
                            TextButton(
                                onClick = { vm.removePhoto(index) },
                                modifier = Modifier.align(Alignment.TopEnd),
                            ) { Text("✕") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = !state.pickingPhoto && state.photoRefs.size < MAX_PHOTOS,
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f),
                ) { Text("📷 拍照") }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    enabled = !state.pickingPhoto && state.photoRefs.size < MAX_PHOTOS,
                    onClick = vm::pickPhoto,
                    modifier = Modifier.weight(1f),
                ) { Text("🖼️ 相册") }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "已选 ${state.photoRefs.size}/$MAX_PHOTOS 张",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.photoRefs.isNotEmpty()) {
                TextButton(onClick = vm::clearPhoto) { Text("清空全部") }
            }
        }
    }
}

@Composable
private fun MessageSection(state: BuryUiState, vm: BuryViewModel) {
    SectionTitle(text = "留言")

    OutlinedTextField(
        value = state.message,
        onValueChange = vm::onMessageChange,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        label = { Text("给找到它的人留一句话") },
        minLines = 3,
        supportingText = {
            Text("${state.message.length}/$MESSAGE_MAX_LENGTH")
        },
    )
}

/**
 * 可选：给下一位藏一句线索。
 *
 * 填了就随这次埋藏一起入库，别人找到这条宝藏后才会看到内容，
 * 用来指引同一地点接龙链的下一环；不填就是普通的单点宝藏。
 */
@Composable
private fun ClueSection(state: BuryUiState, vm: BuryViewModel) {
    SectionTitle(text = "可选：给下一位藏一句线索")

    OutlinedTextField(
        value = state.clue,
        onValueChange = vm::onClueChange,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        label = { Text("下一条宝藏大概在哪？") },
        placeholder = { Text("例：回到图书馆门口，往东数第三棵树") },
        minLines = 2,
        supportingText = {
            Text("${state.clue.length}/$CLUE_MAX_LENGTH · 填了才算接龙，别人找到这条后才看得到")
        },
    )
}

@Composable
private fun AnonymousSection(state: BuryUiState, vm: BuryViewModel) {
    SectionTitle(text = "匿名")

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "🕶️", fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "匿名埋藏", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "打开后，找到它的人只会看到「神秘人」",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.anonymous,
                onCheckedChange = vm::onAnonymousChange,
            )
        }
    }
}

@Composable
private fun NearbyHintDialog(
    nearby: List<Treasure>,
    onSameSpot: () -> Unit,
    onNotSameSpot: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onNotSameSpot,
        title = { Text("这附近已经有宝藏") },
        text = {
            Column {
                Text("50 米内已有 ${nearby.size} 个宝藏：")
                Spacer(Modifier.height(8.dp))
                nearby.take(3).forEach { treasure ->
                    Text(
                        text = "· 第 ${treasure.ordinalInSpot} 次 · ${treasure.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("是同一个地方吗？")
            }
        },
        confirmButton = { TextButton(onClick = onSameSpot) { Text("是，同一个地方") } },
        dismissButton = { TextButton(onClick = onNotSameSpot) { Text("不是") } },
    )
}

@Composable
private fun BurySuccess(
    ordinal: Int,
    onFindTreasure: () -> Unit,
    onHome: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "🎉", fontSize = 52.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "宝藏已埋下",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "这是该地点的第 $ordinal 次宝藏",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onFindTreasure,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = MaterialTheme.shapes.large,
        ) { Text("去找宝藏") }

        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onHome,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = MaterialTheme.shapes.large,
        ) { Text("回到首页") }
    }
}

private fun formatPoint(point: GeoPoint): String = "%.5f, %.5f".format(point.lat, point.lng)

private fun pointSourceLabel(state: BuryUiState): String = when {
    state.locating -> "正在获取定位…"
    state.point == null -> "定位失败，点「在地图上选点」手动指定位置"
    state.pointSource == PointSource.INITIAL -> "沿用原宝藏坐标，不重新定位"
    state.pointSource == PointSource.MAP -> "地图上手动选的点"
    else -> "来自当前定位"
}
