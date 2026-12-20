package com.torch.launcher.core.profile

import com.torch.launcher.R
import com.tencent.mmkv.MMKV
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PlayerProfile {

    private val mm: MMKV = MMKV.mmkvWithID(FILE)

    fun checkedToday(): Boolean = mm.decodeString(KEY_LAST_CHECK, "") == today()

    fun streak(): Int = mm.decodeInt(KEY_STREAK, 0)

    fun totalCheckIns(): Int = mm.decodeInt(KEY_TOTAL_CHECK, 0)

    fun bestStreak(): Int = mm.decodeInt(KEY_BEST_STREAK, 0)

    fun checkIn(): CheckInResult {
        val day = today()
        if (mm.decodeString(KEY_LAST_CHECK, "") == day) {
            return CheckInResult(false, streak(), 0, coins())
        }
        val yesterday = dateOffset(-1)
        val last = mm.decodeString(KEY_LAST_CHECK, "")
        val nextStreak = if (last == yesterday) mm.decodeInt(KEY_STREAK, 0) + 1 else 1
        val reward = 10 + (nextStreak.coerceAtMost(7) - 1) * 2
        mm.encode(KEY_LAST_CHECK, day)
        mm.encode(KEY_STREAK, nextStreak)
        mm.encode(KEY_BEST_STREAK, maxOf(nextStreak, mm.decodeInt(KEY_BEST_STREAK, 0)))
        mm.encode(KEY_TOTAL_CHECK, mm.decodeInt(KEY_TOTAL_CHECK, 0) + 1)
        mm.encode(KEY_COINS, coins() + reward)

        val history = (mm.decodeString(KEY_HISTORY, "") + ",$day")
            .split(',').filter { it.length == 10 }.takeLast(400).joinToString(",")
        mm.encode(KEY_HISTORY, history)
        return CheckInResult(true, nextStreak, reward, coins())
    }

    fun checkInDates(days: Int = 42): Set<String> {
        val out = HashSet<String>()
        for (i in 0 until days) out.add(dateOffset(-i))
        val raw = mm.decodeString(KEY_HISTORY, "") ?: ""
        return out.filter { raw.contains(it) }.toSet()
    }

    fun coins(): Int = mm.decodeInt(KEY_COINS, 0)

    fun launchCount(): Long = mm.decodeLong(KEY_LAUNCHES, 0L)

    fun playCount(): Long = mm.decodeLong(KEY_PLAYS, 0L)

    fun playMinutes(): Long = mm.decodeLong(KEY_MINUTES, 0L)

    fun firstSeenAt(): Long = mm.decodeLong(KEY_FIRST_SEEN, 0L)

    fun recordLaunch() {
        if (mm.decodeLong(KEY_FIRST_SEEN, 0L) == 0L) {
            mm.encode(KEY_FIRST_SEEN, System.currentTimeMillis())
        }
        mm.encode(KEY_LAUNCHES, launchCount() + 1)
    }

    fun recordPlay(minutes: Long = 0L) {
        mm.encode(KEY_PLAYS, playCount() + 1)
        if (minutes > 0) mm.encode(KEY_MINUTES, playMinutes() + minutes)
    }

    fun addPlayMinutes(minutes: Long) {
        if (minutes > 0) mm.encode(KEY_MINUTES, playMinutes() + minutes)
    }

    fun snapshot(): Stats = Stats(
        launches = launchCount(),
        plays = playCount(),
        minutes = playMinutes(),
        checkIns = totalCheckIns(),
        streak = streak(),
        bestStreak = bestStreak(),
        coins = coins(),
        firstSeenAt = firstSeenAt(),
    )

    fun achievements(): List<Achievement> {
        val s = snapshot()
        return listOf(
            Achievement("first", "初次点火", "第一次打开火把启动器", s.launches >= 1, "1 次启动", s.launches, 1, R.drawable.ic_flame),
            Achievement("play1", "启程", "第一次启动游戏", s.plays >= 1, "1 次游玩", s.plays, 1, R.drawable.ic_gamepad),
            Achievement("play10", "老手", "累计启动游戏 10 次", s.plays >= 10, "10 次游玩", s.plays, 10, R.drawable.ic_sword),
            Achievement("check3", "坚持不懈", "连续签到 3 天", s.bestStreak >= 3, "连续 3 天", s.bestStreak.toLong(), 3, R.drawable.ic_calendar),
            Achievement("check7", "一周之约", "连续签到 7 天", s.bestStreak >= 7, "连续 7 天", s.bestStreak.toLong(), 7, R.drawable.ic_trophy),
            Achievement("time60", "沉浸其中", "累计游玩 60 分钟", s.minutes >= 60, "60 分钟", s.minutes, 60, R.drawable.ic_hourglass),
        )
    }

    companion object {
        const val FILE = "torch.profile"
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_STREAK = "streak"
        private const val KEY_BEST_STREAK = "best_streak"
        private const val KEY_TOTAL_CHECK = "total_check"
        private const val KEY_HISTORY = "check_history"
        private const val KEY_COINS = "coins"
        private const val KEY_LAUNCHES = "launches"
        private const val KEY_PLAYS = "plays"
        private const val KEY_MINUTES = "minutes"
        private const val KEY_FIRST_SEEN = "first_seen"

        private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        private fun today(): String = dayFmt.format(Date())

        private fun dateOffset(days: Int): String {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, days)
            return dayFmt.format(cal.time)
        }
    }
}

data class CheckInResult(
    val success: Boolean,
    val streak: Int,
    val reward: Int,
    val coins: Int,
)

data class Stats(
    val launches: Long,
    val plays: Long,
    val minutes: Long,
    val checkIns: Int,
    val streak: Int,
    val bestStreak: Int,
    val coins: Int,
    val firstSeenAt: Long,
)

data class Achievement(
    val id: String,
    val title: String,
    val desc: String,
    val unlocked: Boolean,
    val targetLabel: String,
    val progress: Long,
    val target: Long,
    val iconRes: Int,
)
