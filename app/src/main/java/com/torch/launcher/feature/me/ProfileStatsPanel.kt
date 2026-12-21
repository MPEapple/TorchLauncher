package com.torch.launcher.feature.me

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.profile.Achievement
import com.torch.launcher.core.profile.Stats
import com.torch.launcher.ui.theme.TorchPalette

private val Cream = TorchPalette.Paper
private val Wood = TorchPalette.WoodEdge
private val Green = TorchPalette.Grass

@Composable
fun ProfileStatsPanel() {
    val profile = AppGraph.profile
    val stats = profile.snapshot()
    val achievements = profile.achievements()

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Cream)
            .border(2.dp, Wood, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Text(
            stringResource(R.string.stat_profile),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = TorchPalette.Ink,
        )
        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(
                R.drawable.ic_flame,
                "${stats.launches}",
                stringResource(R.string.stat_launches),
                Modifier.weight(1f),
            )
            StatCell(R.drawable.ic_gamepad, "${stats.plays}", stringResource(R.string.stat_plays), Modifier.weight(1f))
            StatCell(
                R.drawable.ic_hourglass,
                "${stats.minutes}",
                stringResource(R.string.stat_minutes),
                Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "成就 · ${achievements.count { it.unlocked }}/${achievements.size}",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TorchPalette.Ink,
        )
        Spacer(Modifier.height(8.dp))

        achievements.forEach { ach ->
            AchievementRow(ach)
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun StatCell(iconRes: Int, value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFE7D8B4))
            .border(1.dp, TorchPalette.WoodMid, RoundedCornerShape(8.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TorchPalette.Ink)
        Text(label, fontSize = 10.sp, color = Color(0xFF7A6A50), textAlign = TextAlign.Center)
    }
}

@Composable
private fun AchievementRow(ach: Achievement) {
    val pct = if (ach.target <= 0) 1f else (ach.progress.toFloat() / ach.target).coerceIn(0f, 1f)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (ach.unlocked) Color(0xFFE3F0D0) else Color(0xFFEFE7D2))
            .border(1.dp, if (ach.unlocked) Green else Color(0xFFC9B694), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (ach.unlocked) Green else Color(0xFFC9B694)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(ach.iconRes),
                contentDescription = ach.title,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ach.title + if (ach.unlocked) "  ✓" else "",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TorchPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (ach.unlocked) ach.desc else "${ach.desc} · ${ach.targetLabel}",
                fontSize = 10.sp,
                color = Color(0xFF7A6A50),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFD8CCAE)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(pct)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (ach.unlocked) Green else Color(0xFFB1975C)),
                )
            }
        }
    }
}
