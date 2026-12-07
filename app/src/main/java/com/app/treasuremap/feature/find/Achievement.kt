package com.app.treasuremap.feature.find

import android.content.Context
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.Treasure
import java.util.Calendar

/** 全部成就项，声明顺序即展示顺序 */
internal enum class Achievement(
    val emoji: String,
    val title: String,
    val description: String,
) {
    FIRST_BURY("🌱", "初次埋藏", "埋下第一个宝藏"),
    FIRST_FIND("🔍", "初次寻获", "找到第一个宝藏"),
    SAME_SPOT_FIVE("🏺", "同点五连", "在同一个地点埋满 5 个宝藏"),
    MIDNIGHT_FIND("🌙", "深夜寻宝", "在凌晨 0 点到 5 点之间找到宝藏"),
    RARE_HUNTER("💎", "稀有猎人", "找到一条沉睡超过 $RARE_AFTER_DAYS 天的宝藏"),
    COLLECTOR_FIVE("📚", "收藏五件", "累计找到 5 个宝藏"),
    BURY_MASTER_FIVE("🧭", "埋藏达人", "累计埋下 5 个宝藏"),
}

/** 我在当前账号下的寻宝足迹，成就全部由它推导 */
internal data class FindHistory(
    val buried: List<Treasure>,
    val found: List<Treasure>,
)

/** 单个地点埋满这个数量，算"同点五连" */
private const val SAME_SPOT_TARGET = 5

/** 深夜档：0 点到 5 点，含 0 点不含 5 点 */
private const val MIDNIGHT_START_HOUR = 0
private const val MIDNIGHT_END_HOUR = 5

/** 累计数量类成就的门槛 */
private const val COLLECT_TARGET = 5
private const val BURY_TARGET = 5

/** 读取足迹；任一查询失败都按空处理，页面照常展示 */
internal suspend fun loadFindHistory(deps: AppDependencies, userId: String): FindHistory {
    val buried = runCatching { deps.treasureRepository.listBuriedBy(userId) }
        .getOrDefault(emptyList())
    val found = runCatching { deps.treasureRepository.listFoundBy(userId) }
        .getOrDefault(emptyList())
    return FindHistory(buried = buried, found = found)
}

/** 由足迹推导已解锁的成就 */
internal fun evaluateAchievements(history: FindHistory): List<Achievement> =
    Achievement.values().filter { achieved(it, history) }

private fun achieved(achievement: Achievement, history: FindHistory): Boolean =
    when (achievement) {
        Achievement.FIRST_BURY -> history.buried.isNotEmpty()
        Achievement.FIRST_FIND -> history.found.isNotEmpty()
        Achievement.SAME_SPOT_FIVE ->
            history.buried.groupingBy { it.spotKey }.eachCount().any { it.value >= SAME_SPOT_TARGET }
        Achievement.MIDNIGHT_FIND -> history.found.any { foundInMidnight(it) }
        Achievement.RARE_HUNTER -> history.found.any { foundWhileRare(it) }
        Achievement.COLLECTOR_FIVE -> history.found.size >= COLLECT_TARGET
        Achievement.BURY_MASTER_FIVE -> history.buried.size >= BURY_TARGET
    }

private fun foundInMidnight(treasure: Treasure): Boolean {
    val at = treasure.foundAt ?: return false
    val hour = Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.HOUR_OF_DAY)
    return hour in MIDNIGHT_START_HOUR until MIDNIGHT_END_HOUR
}

/** 找到那一刻，这条宝藏是否已经沉睡超过稀有天数 */
private fun foundWhileRare(treasure: Treasure): Boolean {
    val at = treasure.foundAt ?: return false
    return at - treasure.createdAt >= RARE_AFTER_DAYS * MILLIS_PER_DAY
}

/**
 * 成就解锁时间记在本机，按账号分开存。
 * 解锁条件本身是推导出来的，这里只补"第一次达成是什么时候"。
 */
internal class AchievementStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun unlockedAt(userId: String, achievement: Achievement): Long? =
        prefs.getLong(key(userId, achievement), 0L).takeIf { it > 0L }

    /** 记下尚未记录的成就，返回这一次新记下的（调用方用来提示新解锁） */
    fun record(userId: String, achievements: List<Achievement>, at: Long): List<Achievement> {
        val fresh = achievements.filter { !prefs.contains(key(userId, it)) }
        if (fresh.isEmpty()) return emptyList()
        prefs.edit().apply {
            fresh.forEach { putLong(key(userId, it), at) }
        }.apply()
        return fresh
    }

    private fun key(userId: String, achievement: Achievement): String =
        "$userId:${achievement.name}"

    private companion object {
        const val PREF_NAME = "find_achievements"
    }
}
