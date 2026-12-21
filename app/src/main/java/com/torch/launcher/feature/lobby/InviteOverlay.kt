package com.torch.launcher.feature.lobby

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.torch.launcher.R
import com.torch.launcher.core.lobby.InviteInfo
import com.torch.launcher.ui.theme.TorchPalette

// 木牌风：整屏木底 + 木牌卡片，无紫渐变无发光。
private val InviteBg = Color(0xFFE9C98A)
private val InvitePaper = TorchPalette.TabPaper
private val InviteWood = TorchPalette.Wood
private val InviteEdge = TorchPalette.WoodDark

/**
 * 邀请弹窗：从屏幕上方滑下，盖满整屏。
 * 谁喊你、进哪个房间，一眼看到。
 */
@Composable
fun InviteOverlay(
    invite: InviteInfo?,
    avatarUrl: String? = null,
    onAccept: (InviteInfo) -> Unit,
    onDecline: (InviteInfo) -> Unit,
) {
    AnimatedVisibility(
        visible = invite != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
    ) {
        val cur = invite ?: return@AnimatedVisibility
        BackHandler { onDecline(cur) }

        Box(
            Modifier
                .fillMaxSize()
                .background(InviteBg)
                .clickable(enabled = false) {},
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.invite_title),
                    color = InviteWood,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(24.dp))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(InvitePaper)
                        .border(2.dp, InviteEdge, RoundedCornerShape(6.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = null,
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(cur.from_name, color = InviteWood, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.invite_subtitle),
                        color = InviteWood.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${cur.room_title} · ${cur.room_code}",
                        color = InviteWood,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(Modifier.height(28.dp))
                Text(
                    stringResource(R.string.invite_accept),
                    color = InviteWood,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(InvitePaper)
                        .border(2.dp, InviteEdge, RoundedCornerShape(6.dp))
                        .clickable(onClick = { onAccept(cur) })
                        .padding(vertical = 12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.invite_decline),
                    color = InviteWood.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = { onDecline(cur) })
                        .padding(vertical = 10.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
