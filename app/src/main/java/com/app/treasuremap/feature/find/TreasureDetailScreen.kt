package com.app.treasuremap.feature.find

import androidx.compose.foundation.lazy.items

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.core.util.formatDistance
import com.app.treasuremap.core.util.haversineMeters
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureStatus
import java.util.Calendar
import kotlinx.coroutines.launch

/** 找到后留言的字数上限 */
private const val FIND_NOTE_MAX_LENGTH = 60

/**
 * 宝藏详情页：展示大图、完整留言、距离与埋藏者，提供"我已找到"流程。
 *
 * 找到之后依次是：确认找到 → 给下一位寻宝人留一句话 → 是否再埋一个。
 * 留言写进 treasures.extra，同一 spotKey 下的留言汇总成本地点的「到此一游」墙。
 */
@Composable
fun TreasureDetailScreen(deps: AppDependencies, treasureId: String) {
    val scope = rememberCoroutineScope()

    var treasure by remember(treasureId) { mutableStateOf<Treasure?>(null) }
    var loaded by remember(treasureId) { mutableStateOf(false) }
    var distance by remember { mutableStateOf<Double?>(null) }
    var me by remember { mutableStateOf<String?>(null) }
    var spotNotes by remember { mutableStateOf<List<Treasure>>(emptyList()) }
    var chainLinks by remember { mutableStateOf<List<ChainLink>>(emptyList()) }

    var showFoundDialog by remember { mutableStateOf(false) }
    var marking by remember { mutableStateOf(false) }

    var noteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var savingNote by remember { mutableStateOf(false) }

    /** 留言是"刚找到"流程的一部分时，写完 / 跳过后才继续问是否再埋 */
    var noteAfterFound by remember { mutableStateOf(false) }
    var askRebury by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun refreshSpot(spotKey: String) {
        val all = runCatching { deps.treasureRepository.listBySpot(spotKey) }
            .getOrDefault(emptyList())
        spotNotes = all
            .filter { !it.findNote.isNullOrBlank() }
            .sortedByDescending { it.foundAt ?: 0L }
        chainLinks = buildChain(all)
    }

    LaunchedEffect(treasureId) {
        me = runCatching { deps.userRepository.currentUser() }.getOrNull()
        val t = runCatching { deps.treasureRepository.getById(treasureId) }.getOrNull()
        treasure = t
        loaded = true
        if (t != null) {
            val p = runCatching { deps.locationProvider.currentLocation() }.getOrNull()
            distance = p?.let { haversineMeters(it, t.point) }
            refreshSpot(t.spotKey)
        }
    }

    val t = treasure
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
    if (t == null) {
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
            Button(onClick = { deps.navigator.back() }) { Text("返回") }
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
                    text = "宝藏详情",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        t.status == TreasureStatus.FOUND -> "已被找到"
                        isRareTreasure(t) -> "💎 稀有 · 已沉睡 ${daysSince(t)} 天"
                        else -> "还等着你来发现"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isRareTreasure(t)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = "💎 稀有",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (t.ordinalInSpot > 1) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "第 ${t.ordinalInSpot} 次",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = t.name.ifBlank { "未命名宝藏" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))

            if (t.photoUrls.size <= 1) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    TreasurePhoto(
                        photoRef = t.photoUrls.firstOrNull().orEmpty(),
                        deps = deps,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(t.photoUrls) { url ->
                        Surface(
                            modifier = Modifier.width(260.dp).height(260.dp),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            TreasurePhoto(
                                photoRef = url,
                                deps = deps,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "共 ${t.photoUrls.size} 张 · 左右滑动查看",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "留言",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(text = t.message, style = MaterialTheme.typography.bodyLarge)

            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    InfoRow("📏 距离", distance?.let { formatDistance(it) } ?: "未知")
                    InfoRow("🧑 埋藏者", t.displayCreator)
                    InfoRow("📅 埋藏时间", formatTime(t.createdAt))
                    InfoRow(
                        "🏁 状态",
                        when {
                            t.status == TreasureStatus.FOUND -> "已找到"
                            isRareTreasure(t) -> "稀有 · 沉睡 ${daysSince(t)} 天"
                            else -> "等待发现"
                        },
                    )
                    if (isFirstFinder(t)) {
                        InfoRow("🏅 首发现", t.foundBy.orEmpty())
                    }
                }
            }

            if (isRareTreasure(t)) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = "💎 这条宝藏已经沉睡 ${daysSince(t)} 天，还没人找到它。",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            val currentLink = chainLinks.firstOrNull { it.treasure.id == t.id }
            if (currentLink != null && chainLinks.size > 1) {
                Spacer(Modifier.height(24.dp))
                ChainSection(
                    links = chainLinks,
                    current = currentLink,
                    onOpen = { id -> deps.navigator.toTreasureDetail(id) },
                )
            }

            if (spotNotes.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                NoteWall(notes = spotNotes)
            }

            Spacer(Modifier.height(24.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { deps.navigator.toProximity(t.id) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = MaterialTheme.shapes.large,
                ) { Text("🧭 寻宝指引") }
                Spacer(Modifier.width(10.dp))
                Button(
                    enabled = t.status == TreasureStatus.AVAILABLE && !marking,
                    onClick = { showFoundDialog = true },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(
                        text = when {
                            marking -> "标记中…"
                            t.status == TreasureStatus.FOUND -> "已被找到"
                            else -> "✅ 我已找到"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (t.status == TreasureStatus.FOUND &&
                me != null &&
                t.foundBy == me &&
                t.findNote.isNullOrBlank()
            ) {
                TextButton(
                    onClick = {
                        // 保留上一次的草稿：网络失败后重新打开还能接着写
                        noteAfterFound = false
                        noteDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("✍️ 补一句「到此一游」") }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showFoundDialog) {
        AlertDialog(
            onDismissRequest = { showFoundDialog = false },
            title = { Text("确认找到这个宝藏？") },
            text = { Text("标记后会把它从附近列表沉底，并给埋下它的人发一条消息。") },
            confirmButton = {
                TextButton(onClick = {
                    showFoundDialog = false
                    noteAfterFound = true
                    scope.launch {
                        marking = true
                        runCatching { deps.treasureRepository.markFound(t.id) }
                        val fresh = runCatching { deps.treasureRepository.getById(t.id) }.getOrNull()
                        marking = false
                        if (fresh != null) {
                            treasure = fresh
                            refreshSpot(fresh.spotKey)
                        }
                        when {
                            me == null -> errorMessage = "登录状态已失效，请重新登录后再试"
                            fresh == null -> errorMessage = "标记失败，请检查网络后重试"
                            fresh.foundBy == null -> errorMessage = "标记没生效，请稍后再试"
                            fresh.foundBy == me -> {
                                noteDraft = ""
                                noteDialog = true
                            }
                            else -> errorMessage = "慢了一步，这个宝藏已经被 ${fresh.foundBy} 找到了"
                        }
                    }
                }) { Text("确认找到") }
            },
            dismissButton = {
                TextButton(onClick = { showFoundDialog = false }) { Text("取消") }
            },
        )
    }

    if (noteDialog) {
        AlertDialog(
            // 返回键 / 点外部等同于"跳过"；草稿不清，之后还能从详情页补写
            onDismissRequest = {
                noteDialog = false
                if (noteAfterFound) askRebury = true
            },
            title = { Text("🎉 找到了！") },
            text = {
                Column {
                    Text(
                        text = "给下一位寻宝人留一句话，它会留在这个地点的「到此一游」墙上。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it.take(FIND_NOTE_MAX_LENGTH) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("写点什么…") },
                        minLines = 2,
                        supportingText = { Text("${noteDraft.length}/$FIND_NOTE_MAX_LENGTH") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !savingNote && noteDraft.isNotBlank(),
                    onClick = {
                        scope.launch {
                            savingNote = true
                            val ok = runCatching {
                                deps.treasureRepository.addFindNote(t.id, noteDraft.trim())
                            }.isSuccess
                            savingNote = false
                            noteDialog = false
                            if (!ok) {
                                // 保存失败就不接着弹"再埋一个"，否则两个对话框会叠在一起
                                errorMessage = "留言没保存上，可以稍后在详情页补一句"
                            } else if (noteAfterFound) {
                                askRebury = true
                            }

                            runCatching { deps.treasureRepository.getById(t.id) }.getOrNull()?.let {
                                treasure = it
                                refreshSpot(it.spotKey)
                            }
                        }
                    },
                ) { Text(if (savingNote) "保存中…" else "留下") }
            },
            dismissButton = {
                TextButton(onClick = {
                    noteDialog = false
                    if (noteAfterFound) askRebury = true
                }) { Text("跳过") }
            },
        )
    }

    if (askRebury) {
        AlertDialog(
            onDismissRequest = { askRebury = false },
            title = { Text("要再埋一个吗？") },
            text = { Text("可以在同一个地点埋下新的宝藏，它会是该地点的第 ${t.ordinalInSpot + 1} 次。") },
            confirmButton = {
                TextButton(onClick = {
                    askRebury = false
                    deps.navigator.toBury(t.point)
                }) { Text("再埋一个") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askRebury = false
                    deps.navigator.back()
                }) { Text("离开") }
            },
        )
    }

    val message = errorMessage
    if (message != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("没成功") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) { Text("好") }
            },
        )
    }
}

/** 本地点的"到此一游"墙：这一地点各位找到者留下的留言 */
@Composable
private fun NoteWall(notes: List<Treasure>) {
    Text(
        text = "🏷 到此一游",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "这个地点的寻宝留言",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))

    notes.forEach { note ->
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "🙋 ${note.foundBy.orEmpty()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatTime(note.foundAt ?: 0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(text = note.findNote.orEmpty(), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * 寻宝接龙：同一点位的多次埋藏串成一条链。
 * 上一环被找到之后，下一环的位置才解锁；线索是埋藏者当时可选留下的那句话，
 * 存在本条宝藏里，本条被找到之后才解开。
 */
@Composable
private fun ChainSection(
    links: List<ChainLink>,
    current: ChainLink,
    onOpen: (String) -> Unit,
) {
    Text(
        text = "🔗 寻宝接龙",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "这个地点已经串成 ${links.size} 环，你在${current.ringLabel()}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))

    val previous = links.firstOrNull { it.ring == current.ring - 1 }
    val next = links.firstOrNull { it.ring == current.ring + 1 }

    if (previous != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "上一环 · 第 ${previous.ring} 环",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (previous.treasure.foundBy != null) "已找到" else "尚未找到",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        previous.sealedClue -> "🔒 上一环里藏着线索，找到它才会解开"
                        previous.clue != null -> "🧩 上一环的线索：${previous.clue}"
                        else -> "🧩 上一环没有藏线索，只能靠现场找"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { onOpen(previous.treasure.id) }) {
                    Text("回到上一环")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (next != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "下一环 · 第 ${next.ring} 环",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (next.unlocked) "已解锁" else "待解锁",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        current.clue != null -> "🧩 本条藏给下一位的线索：${current.clue}"
                        current.sealedClue -> "🔒 本条里藏着线索，找到之后才会解开"
                        else -> "本条没有藏线索，下一处只能靠现场找"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (next.unlocked) {
                        "这一环已经解开，可以顺着去找下一处了"
                    } else {
                        "🔒 找到本条之后才会解锁下一环的位置"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    enabled = next.unlocked,
                    onClick = { onOpen(next.treasure.id) },
                ) {
                    Text(if (next.unlocked) "走向下一环" else "尚未解锁")
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                text = "🏁 这是本地点接龙链的最后一环",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

private fun formatTime(ts: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    return "%04d-%02d-%02d %02d:%02d".format(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH),
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
    )
}
