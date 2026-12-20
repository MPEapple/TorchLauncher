package com.torch.launcher.core.profile

import com.torch.launcher.R
import com.tencent.mmkv.MMKV

class PlayerProfile {

    private val mm: MMKV = MMKV.mmkvWithID(FILE)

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
        firstSeenAt = firstSeenAt(),
    )

    fun achievements(): List<Achievement> {
        val s = snapshot()
        return listOf(
            Achievement("first", "初次点火", "第一次打开火把启动器", s.launches >= 1, "1 次启动", s.launches, 1, R.drawable.ic_flame),
            Achievement("play1", "启程", "第一次启动游戏", s.plays >= 1, "1 次游玩", s.plays, 1, R.drawable.ic_gamepad),
            Achievement("play10", "老手", "累计启动游戏 10 次", s.plays >= 10, "10 次游玩", s.plays, 10, R.drawable.ic_sword),
            Achievement("time60", "沉浸其中", "累计游玩 60 分钟", s.minutes >= 60, "60 分钟", s.minutes, 60, R.drawable.ic_hourglass),
        )
    }

    companion object {
        const val FILE = "torch.profile"
        private const val KEY_LAUNCHES = "launches"
        private const val KEY_PLAYS = "plays"
        private const val KEY_MINUTES = "minutes"
        private const val KEY_FIRST_SEEN = "first_seen"

    }
}

data class Stats(
    val launches: Long,
    val plays: Long,
    val minutes: Long,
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
