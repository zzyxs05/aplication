package com.app.treasuremap

import com.app.treasuremap.feature.notify.relativeTime
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class RelativeTimeTest {

    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    @Test
    fun futureTimestamp_showsJustNow() {
        assertEquals("刚刚", relativeTime(now + 5 * minute, now))
    }

    @Test
    fun underOneMinute_showsJustNow() {
        assertEquals("刚刚", relativeTime(now - 59_000L, now))
    }

    @Test
    fun underOneHour_showsMinutes() {
        assertEquals("1 分钟前", relativeTime(now - minute, now))
        assertEquals("59 分钟前", relativeTime(now - 59 * minute, now))
    }

    @Test
    fun underOneDay_showsHours() {
        assertEquals("1 小时前", relativeTime(now - hour, now))
        assertEquals("23 小时前", relativeTime(now - 23 * hour, now))
    }

    @Test
    fun yesterday_window_isOneToOneAndTwoDays() {
        assertEquals("昨天", relativeTime(now - day, now))
        assertEquals("昨天", relativeTime(now - 2 * day + 1, now))
    }

    @Test
    fun twoToSevenDays_showsDays() {
        assertEquals("2 天前", relativeTime(now - 2 * day, now))
        assertEquals("6 天前", relativeTime(now - 7 * day + 1, now))
    }

    @Test
    fun oneWeekOrOlder_showsAbsoluteDate() {
        val at = Calendar.getInstance(Locale.getDefault()).apply {
            set(2026, Calendar.NOVEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("11月20日", relativeTime(at, at + 8 * day))
    }
}
