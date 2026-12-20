package com.torch.launcher.ui

import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.feature.account.AccountScreen
import com.torch.launcher.feature.crash.CrashScreen
import com.torch.launcher.feature.discover.DiscoverScreen
import com.torch.launcher.feature.detail.InstanceDetailScreen
import com.torch.launcher.feature.game.GameActivity
import com.torch.launcher.feature.home.LauncherViewModel
import com.torch.launcher.feature.layout.LayoutMarketScreen
import com.torch.launcher.feature.lobby.LobbyGateHost
import com.torch.launcher.feature.lobby.FriendsScreen
import com.torch.launcher.feature.lobby.InviteOverlay
import com.torch.launcher.feature.lobby.LobbyHallScreen
import com.torch.launcher.feature.lobby.SocialEvent
import com.torch.launcher.feature.lobby.SocialViewModel
import com.torch.launcher.feature.lobby.LobbyScreen
import com.torch.launcher.feature.manage.ManageScreen
import com.torch.launcher.feature.mod.ModScreen
import com.torch.launcher.feature.netease.BottomWoodBar
import com.torch.launcher.feature.netease.CheckInSheet
import com.torch.launcher.feature.netease.FeedPage
import com.torch.launcher.feature.netease.GameHomePage
import com.torch.launcher.feature.netease.InstanceListPage
import com.torch.launcher.feature.resource.PackScreen
import com.torch.launcher.feature.server.ServerScreen
import com.torch.launcher.feature.settings.SettingsScreen
import com.torch.launcher.feature.skin.SkinStealerScreen
import com.torch.launcher.feature.skin.SkinWardrobeScreen

// 联机子标签木牌色
private val TabWood = androidx.compose.ui.graphics.Color(0xFF5A3A16)
private val TabPaper = androidx.compose.ui.graphics.Color(0xFFF3D9A4)

private const val TAB_FEED = 0
private const val TAB_FRIENDS = 1
private const val TAB_GAME = 2
private const val TAB_COMMUNITY = 3
private const val TAB_ME = 4

@Composable
fun MainScreen(vm: LauncherViewModel = viewModel(), socialVm: SocialViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(TAB_GAME) }
    var overlay by rememberSaveable { mutableStateOf("") }
    var showSaves by rememberSaveable { mutableStateOf(false) }
    var showVersions by rememberSaveable { mutableStateOf(false) }
    var showCheckIn by rememberSaveable { mutableStateOf(false) }
    var lanSignal by rememberSaveable { mutableIntStateOf(0) }
    /** 联机 tab 子页：0 房间大厅（默认）/ 1 服务器列表 + LAN 扫描。 */
    var lobbySubTab by rememberSaveable { mutableIntStateOf(0) }
    var showFriends by rememberSaveable { mutableStateOf(false) }
    var currentInvite by remember { mutableStateOf<com.torch.launcher.core.lobby.InviteInfo?>(null) }
    val ctx = LocalContext.current

    BackHandler(enabled = overlay.isNotEmpty() || showSaves || showVersions || showCheckIn || tab != TAB_GAME) {
        val head = overlay.substringBefore(':')
        val arg = overlay.substringAfter(':', "")
        when {
            showCheckIn -> showCheckIn = false
            showVersions -> showVersions = false
            showSaves -> showSaves = false
            head == "mods" || head == "packs" || head == "crash" -> overlay = "detail:$arg"
            head == "stealer" -> overlay = "wardrobe"
            overlay.isNotEmpty() -> overlay = ""
            else -> tab = TAB_GAME
        }
    }

    fun launch(id: String, quickPlay: String? = null) {
        val intent = Intent(ctx, GameActivity::class.java).putExtra(GameActivity.EXTRA_INSTANCE, id)
        if (quickPlay != null) intent.putExtra(GameActivity.EXTRA_QUICK_PLAY, quickPlay)
        ctx.startActivity(intent)
    }

    LaunchedEffect(Unit) {
        socialVm.events.collect { ev ->
            when (ev) {
                is SocialEvent.InviteReceived -> currentInvite = ev.invite
                is SocialEvent.JoinRoom -> {
                    state.selected?.let { inst -> launch(inst.id, "${ev.code}:25565") }
                    currentInvite = null
                }
                else -> Unit
            }
        }
    }



    if (overlay.isNotEmpty()) {
        val head = overlay.substringBefore(':')
        val arg = overlay.substringAfter(':', "")
        when (head) {
            "detail" -> InstanceDetailScreen(
                instanceId = arg,
                onBack = { overlay = "" },
                onLaunch = { launch(arg) },
                onOpenMods = { overlay = "mods:$arg" },
                onOpenPacks = { overlay = "packs:$arg" },
                onOpenCrash = { overlay = "crash:$arg" },
            )
            "mods" -> ModScreen(arg) { overlay = "detail:$arg" }
            "packs" -> PackScreen(arg) { overlay = "detail:$arg" }
            "crash" -> CrashScreen(arg) { overlay = "detail:$arg" }
            "account" -> AccountScreen(onBack = { overlay = "" })
            "layouts" -> LayoutMarketScreen(onBack = { overlay = "" })
            "download" -> DiscoverScreen(
                onBack = { overlay = "" },
                onCreated = { vm.refreshInstances() },
                showBack = true,
            )
            "settings" -> SettingsScreen(
                onBack = { overlay = "" },
                onOpenLayouts = { overlay = "layouts" },
            )
            "wardrobe" -> SkinWardrobeScreen(
                onBack = { overlay = "" },
                onOpenStealer = { overlay = "stealer" },
            )
            "stealer" -> SkinStealerScreen(onBack = { overlay = "wardrobe" })
        }
        return
    }

    if (showVersions) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.action_back),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { showVersions = false }.padding(12.dp),
                    )
                    Text(
                        stringResource(R.string.manage_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                ManageScreen(versions = state.localVersions, onDelete = vm::deleteVersion)
            }
        }
        return
    }

    if (showSaves) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                InstanceListPage(
                    instances = state.instances,
                    onLaunch = { inst ->
                        vm.markPlayed(inst)
                        launch(inst.id)
                    },
                    onOpen = { inst -> overlay = "detail:${inst.id}" },
                    onDelete = vm::deleteInstance,
                    onVersions = { showVersions = true },
                    onAdd = { showSaves = false; overlay = "download" },
                )
            }
        }
        return
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                TAB_FEED -> Box(Modifier.statusBarsPadding()) { FeedPage() }
                TAB_FRIENDS -> Column(Modifier.statusBarsPadding().fillMaxSize()) {
                    // 联机子页切换：房间大厅 / 服务器列表 / 好友
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        @androidx.compose.runtime.Composable fun tabText(label: String, active: Boolean, onClick: () -> Unit) {
                            Text(
                                label,
                                color = TabWood,
                                fontSize = 13.sp,
                                fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                                modifier = Modifier
                                    .clickable(onClick = onClick)
                                    .then(
                                        if (active) Modifier
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                            .background(TabPaper)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                        else Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    ),
                            )
                        }
                        tabText("房间", lobbySubTab == 0) { lobbySubTab = 0 }
                        Spacer(Modifier.size(6.dp))
                        tabText("服务器", lobbySubTab == 1) { lobbySubTab = 1 }
                        Spacer(Modifier.weight(1f))
                        tabText("好友", false) { showFriends = true }
                    }
                    Box(Modifier.fillMaxSize().weight(1f)) {
                        LobbyGateHost(onStayOff = { tab = TAB_FEED }) {
                            if (lobbySubTab == 0) {
                                // 房间大厅：联机核心 —— 建房/加入/准备/开局/房间聊天
                                LobbyHallScreen(
                                    onLaunchGame = { hostIp ->
                                        state.selected?.let { inst ->
                                            launch(inst.id, "$hostIp:25565") // QuickPlay 直连联机房间
                                        } ?: Unit
                                    },
                                    onVpnRequest = {},
                                )
                            } else {
                                LobbyScreen(showBack = false, onBack = {}, scanSignal = lanSignal)
                            }
                        }
                    }
                }
                TAB_GAME -> GameHomePage(
                    current = state.selected,
                    onLaunch = {
                        state.selected?.let { instance ->
                            vm.markPlayed(instance)
                            com.torch.launcher.core.AppGraph.profile.recordPlay()
                            launch(instance.id)
                        }
                    },
                    onOpenDetail = { state.selected?.let { overlay = "detail:${it.id}" } },
                    onSingle = { showSaves = true },
                    onServer = { tab = TAB_FRIENDS },
                    onLan = { tab = TAB_FRIENDS; lanSignal++ },
                    onNet = { overlay = "download" },
                    onContinue = {
                        state.lastPlayed?.let { instance ->
                            vm.markPlayed(instance)
                            com.torch.launcher.core.AppGraph.profile.recordPlay()
                            launch(instance.id)
                        }
                    },
                    onOpenWardrobe = { overlay = "wardrobe" },
                    onCheckIn = { showCheckIn = true },
                    onBannerAction = { action ->
                        when (action) {
                            "checkin" -> showCheckIn = true
                            "versions" -> showVersions = true
                            "server" -> tab = TAB_FRIENDS
                            "skins" -> overlay = "wardrobe"
                        }
                    },
                )
                TAB_COMMUNITY -> Box(Modifier.statusBarsPadding()) {
                    LayoutMarketScreen(onBack = {}, showBack = false)
                }
                else -> Box(Modifier.statusBarsPadding()) {
                    AccountScreen(onBack = {}, showBack = false)
                }
            }
        }

        BottomWoodBar(
            selected = tab,
            items = listOf(
                stringResource(R.string.nt_feed) to Icons.Outlined.Article,
                stringResource(R.string.nt_friends) to Icons.Outlined.People,
                stringResource(R.string.nt_game) to Icons.Filled.SportsEsports,
                stringResource(R.string.nt_community) to Icons.Outlined.Widgets,
                stringResource(R.string.nt_me) to Icons.Outlined.Person,
            ),
            onPick = { tab = it },
        )
    }

    // 好友页（全屏覆盖）
    if (showFriends) {
        FriendsScreen(
            onBack = { showFriends = false },
            onJoinRoom = { code ->
                state.selected?.let { inst -> launch(inst.id, "$code:25565") }
                showFriends = false
            },
            vm = socialVm,
        )
    }

    // 全屏邀请弹窗（从上方丝滑滑下）
    InviteOverlay(
        invite = currentInvite,
        onAccept = { inv -> socialVm.respond(inv, true); currentInvite = null },
        onDecline = { inv -> socialVm.respond(inv, false); currentInvite = null },
    )
    }
}
