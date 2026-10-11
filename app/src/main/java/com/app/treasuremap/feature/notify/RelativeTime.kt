package com.app.treasuremap.feature.notify

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val DAY_MS = 24 * HOUR_MS

/**
 * 消息中心的时间展示。
 *
 * 超过一周就给绝对日期：再说"9 天前"读者反而要自己换算，
 * 绝对日期信息量更大。
 */
fun relativeTime(foundAt: Long, now: Long = System.currentTimeMillis()): String {
    val diff = now - foundAt
    if (diff < 0) return "刚刚"

    return when {
        diff < MINUTE_MS -> "刚刚"
        diff < HOUR_MS -> "${diff / MINUTE_MS} 分钟前"
        diff < DAY_MS -> "${diff / HOUR_MS} 小时前"
        diff < 2 * DAY_MS -> "昨天"
        diff < 7 * DAY_MS -> "${diff / DAY_MS} 天前"
        else -> SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(foundAt))
    }
}
