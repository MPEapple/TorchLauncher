package com.torch.launcher.feature.lobby

import com.torch.launcher.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.torch.launcher.core.lobby.SocialProfile
import com.torch.launcher.ui.theme.TorchPalette

// 木牌风：与联机页同一套色，不另起 Material 通用卡片。
private val SignWood = TorchPalette.Wood
private val SignPaper = TorchPalette.TabPaper
private val SignBg = Color(0xFFE9C98A)
private val SignEdge = TorchPalette.WoodDark
private val SignOnline = Color(0xFF2F7D2F)

/** 好友页：搜 UID 或名字加人，只看在线，不聊天。 */
@Composable
fun FriendsScreen(
    onBack: () -> Unit = {},
    onJoinRoom: (String) -> Unit = {},
    vm: SocialViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val premium = vm.isPremium

    LaunchedEffect(Unit) { vm.start() }
    LaunchedEffect(Unit) {
        vm.events.collect { ev ->
            when (ev) {
                is SocialEvent.JoinRoom -> onJoinRoom(ev.code)
                is SocialEvent.InviteReceived -> Unit // 弹窗在 MainScreen
                is SocialEvent.Toast -> Unit
            }
        }
    }

    Box(Modifier.fillMaxSize().background(SignBg)) {
        if (!premium) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                WoodSign(stringResource(R.string.friend_need_ms), Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.friend_offline_hint), color = SignWood, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.action_back),
                    color = SignWood,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = onBack),
                )
            }
            return@Box
        }

        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.action_back),
                    color = SignWood,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = onBack),
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    stringResource(R.string.friend_title),
                    color = SignWood,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))

            ui.me?.let { WoodSign("我的号 ${meUid(ui.me)}", Modifier.fillMaxWidth()) }
                ?: Text(stringResource(R.string.friend_registering), color = SignWood, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))

            var query = ""
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; vm.search(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.friend_uid_hint), fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(6.dp),
            )

            ui.searchResults.takeIf { it.isNotEmpty() }?.let { results ->
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.friend_found),
                    color = SignWood,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                LazyColumn(Modifier.height(130.dp)) {
                    items(results) { p ->
                        FriendRow(p, stringResource(R.string.friend_add)) { vm.addFriend(p.uid) }
                    }
                }
            }

            ui.error?.let { Text(it, color = Color(0xFFB03030), fontSize = 12.sp) }

            Spacer(Modifier.height(10.dp))
            Text("好友 ${ui.friends.size}", color = SignWood, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(ui.friends) { p ->
                    FriendRow(p, stringResource(R.string.friend_invite)) { vm.inviteToMyRoom(p.uid) }
                }
            }
        }
    }
}

/** 木牌条：木色底 + 深棕边，无渐变无阴影。 */
@Composable
private fun WoodSign(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = SignWood,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SignPaper)
            .border(2.dp, SignEdge, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

private fun meUid(profile: SocialProfile?): String = profile?.uid ?: ""

@Composable
private fun FriendRow(profile: SocialProfile, action: String, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(SignPaper)
            .border(1.dp, SignEdge, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = profile.avatar_url,
            contentDescription = null,
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(profile.nickname, color = SignWood, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile.uid, color = SignWood.copy(alpha = 0.7f), fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                if (profile.online) {
                    Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(SignOnline))
                }
            }
        }
        Text(
            action,
            color = SignWood,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onAction).padding(8.dp),
        )
    }
}
