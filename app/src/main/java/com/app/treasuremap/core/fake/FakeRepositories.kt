package com.app.treasuremap.core.fake

import com.app.treasuremap.contract.NotifyRepository
import com.app.treasuremap.contract.RegisterResult
import com.app.treasuremap.contract.SendCodeResult
import com.app.treasuremap.contract.TreasureRepository
import com.app.treasuremap.contract.UserRepository
import com.app.treasuremap.contract.model.BuryInput
import com.app.treasuremap.contract.model.FindNotification
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.LeaderboardEntry
import com.app.treasuremap.contract.model.Treasure
import com.app.treasuremap.contract.model.TreasureListItem
import com.app.treasuremap.contract.model.TreasureStatus
import com.app.treasuremap.core.util.SAME_SPOT_RADIUS_M
import com.app.treasuremap.core.util.haversineMeters
import com.app.treasuremap.core.util.offsetMeters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

/** 内存假实现：数据只存在内存里，进程重启即清空 */
class FakeTreasureRepository : TreasureRepository {

    private val treasures = mutableListOf<Treasure>()
    private val revision = MutableStateFlow(0L)
    private var spotCounter = 0

    /** 当前登录用户，固定值 */
    var currentUserId: String = "demo_user"

    /** 围绕 [center] 预置 3 个地点共 4 条宝藏，其中一处埋了两次 */
    fun seed(center: GeoPoint) {
        if (treasures.isNotEmpty()) return

        val library = offsetMeters(center, 45.0, 30.0)
        addSeed(library, "石凳下的宝藏", "图书馆门口第三个石凳下面", "demo_user", anonymous = false)
        addSeed(library, "夹缝里的秘密", "还是那个石凳，藏在底下夹缝里", "alice", anonymous = true)

        addSeed(offsetMeters(center, 130.0, 150.0), "看台背后的小洞", "操场看台背面有个小洞", "bob", anonymous = false)
        addSeed(offsetMeters(center, 320.0, 260.0), "花盆藏宝", "食堂二楼窗边的花盆里", "carol", anonymous = false)

        revision.value++
    }

    override suspend fun listSortedByDistance(center: GeoPoint): List<TreasureListItem> =
        treasures
            .map { TreasureListItem(it, haversineMeters(center, it.point)) }
            .sortedWith(
                compareBy(
                    // false < true，所以 AVAILABLE 排在前面，FOUND 沉底
                    { it.treasure.status != TreasureStatus.AVAILABLE },
                    { it.distanceMeters },
                )
            )

    override suspend fun getById(id: String): Treasure? = treasures.firstOrNull { it.id == id }

    override suspend fun bury(input: BuryInput): String {
        val existing = treasures.filter {
            haversineMeters(it.point, input.point) <= SAME_SPOT_RADIUS_M
        }
        val treasure = Treasure(
            id = UUID.randomUUID().toString(),
            point = input.point,
            spotKey = existing.firstOrNull()?.spotKey ?: "spot-${++spotCounter}",
            ordinalInSpot = existing.size + 1,
            name = input.name,
            message = input.message,
            photoUrls = input.photoUrls,
            createdAt = System.currentTimeMillis(),
            createdBy = currentUserId,
            anonymous = input.anonymous,
            clue = input.clue?.trim()?.takeIf { it.isNotEmpty() },
        )
        treasures += treasure
        revision.value++
        return treasure.id
    }

    override suspend fun markFound(id: String, foundAt: Long) {
        val index = treasures.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = treasures[index]
        // 全局状态：已被别人找到就不再覆盖
        if (target.foundBy != null) return
        treasures[index] = target.copy(foundBy = currentUserId, foundAt = foundAt)
        revision.value++
    }

    override suspend fun findNearby(point: GeoPoint, radiusMeters: Double): List<Treasure> =
        treasures.filter { haversineMeters(it.point, point) <= radiusMeters }

    override suspend fun listBuriedBy(userId: String): List<Treasure> =
        treasures.filter { it.createdBy == userId }.sortedByDescending { it.createdAt }

    override suspend fun listFoundBy(userId: String): List<Treasure> =
        treasures.filter { it.foundBy == userId }.sortedByDescending { it.foundAt ?: 0L }

    override suspend fun listBySpot(spotKey: String): List<Treasure> =
        treasures.filter { it.spotKey == spotKey }.sortedBy { it.createdAt }

    override suspend fun addFindNote(id: String, note: String) {
        val index = treasures.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = treasures[index]
        if (target.foundBy == null || target.foundBy != currentUserId) return

        val trimmed = note.trim()
        if (trimmed.isEmpty()) return

        treasures[index] = target.copy(findNote = trimmed)
        revision.value++
    }

    override suspend fun foundLeaderboard(limit: Int): List<LeaderboardEntry> =
        treasures.filter { it.foundBy != null }
            .groupingBy { it.foundBy!! }.eachCount()
            .toLeaderboard(limit)

    override suspend fun buriedLeaderboard(limit: Int): List<LeaderboardEntry> =
        treasures.groupingBy { it.createdBy }.eachCount()
            .toLeaderboard(limit)

    override fun observeChanges(): Flow<Unit> = revision.map { Unit }

    private fun addSeed(point: GeoPoint, name: String, message: String, by: String, anonymous: Boolean) {
        val existing = treasures.filter { haversineMeters(it.point, point) <= SAME_SPOT_RADIUS_M }
        treasures += Treasure(
            id = UUID.randomUUID().toString(),
            point = point,
            spotKey = existing.firstOrNull()?.spotKey ?: "spot-${++spotCounter}",
            ordinalInSpot = existing.size + 1,
            name = name,
            message = message,
            photoUrls = emptyList(),
            createdAt = System.currentTimeMillis() - (10 - treasures.size) * 60_000L,
            createdBy = by,
            anonymous = anonymous,
        )
    }
}

/** 计数降序、并列按 userId 字典序，取前 limit 名 */
private fun Map<String, Int>.toLeaderboard(limit: Int): List<LeaderboardEntry> =
    entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
        .thenBy { it.key })
        .take(limit)
        .map { LeaderboardEntry(it.key, it.value) }

/** 假用户体系：验证码固定为 companion 里的 FAKE_CODE，不真的发邮件 */
class FakeUserRepository : UserRepository {

    private val passwords = mutableMapOf<String, String>()
    private var current: String? = null

    /** 最近用过的 ID。退出登录后不清，对应 TokenStore.rememberedUserId */
    private var remembered: String? = null

    override suspend fun sendEmailCode(email: String): SendCodeResult =
        if (email.contains("@")) {
            SendCodeResult.Sent
        } else {
            SendCodeResult.Failed("邮箱格式不正确")
        }

    override suspend fun register(
        email: String,
        code: String,
        userId: String,
        password: String,
    ): RegisterResult {
        if (!email.contains("@")) return RegisterResult.Failed("邮箱格式不正确")
        if (code != FAKE_CODE) return RegisterResult.InvalidCode
        if (passwords.containsKey(userId)) return RegisterResult.IdTaken
        passwords[userId] = password
        current = userId
        remembered = userId
        return RegisterResult.Success(userId)
    }

    override suspend fun signIn(userId: String, password: String): Boolean {
        if (passwords[userId] != password) return false
        current = userId
        remembered = userId
        return true
    }

    override suspend fun currentUser(): String? = current

    override suspend fun lastUserId(): String? = remembered

    override suspend fun logout() {
        current = null
    }

    companion object {
        /** 开发阶段固定验证码 */
        const val FAKE_CODE = "123456"
    }
}

/** 假消息中心：用 [pushFound] 手工造通知来调试 UI */
class FakeNotifyRepository : NotifyRepository {

    private data class Entry(val ownerId: String, val item: FindNotification)

    private val entries = mutableListOf<Entry>()
    private val revision = MutableStateFlow(0L)

    /** 手工触发一条"我的宝藏被人挖了" */
    fun pushFound(
        ownerId: String,
        treasureId: String,
        treasureMessage: String,
        finderId: String,
        foundAt: Long = System.currentTimeMillis(),
        treasureName: String = "",
    ) {
        entries += Entry(
            ownerId,
            FindNotification(
                treasureId = treasureId,
                treasureName = treasureName,
                treasureMessage = treasureMessage,
                finderId = finderId,
                foundAt = foundAt,
                read = false,
            ),
        )
        revision.value++
    }

    override suspend fun listForOwner(userId: String): List<FindNotification> =
        entries.filter { it.ownerId == userId }
            .map { it.item }
            .sortedByDescending { it.foundAt }

    override suspend fun markAllRead(userId: String) {
        for (i in entries.indices) {
            val entry = entries[i]
            if (entry.ownerId == userId) {
                entries[i] = Entry(entry.ownerId, entry.item.copy(read = true))
            }
        }
        revision.value++
    }

    override fun observeUnreadCount(userId: String): Flow<Int> =
        revision.map { entries.count { it.ownerId == userId && !it.item.read } }
}
