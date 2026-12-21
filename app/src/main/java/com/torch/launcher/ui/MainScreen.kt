package com.torch.launcher.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.lobby.InviteInfo
import com.torch.launcher.feature.account.AccountScreen
import com.torch.launcher.feature.crash.CrashScreen
import com.torch.launcher.feature.detail.InstanceDetailScreen
import com.torch.launcher.feature.discover.DiscoverScreen
import com.torch.launcher.feature.game.GameActivity
import com.torch.launcher.feature.home.LauncherViewModel
import com.torch.mcserver.TorchHostScreen
import com.torch.launcher.feature.layout.LayoutMarketScreen
import com.torch.launcher.feature.lobby.FriendsScreen
import com.torch.launcher.feature.lobby.InviteOverlay
import com.torch.launcher.feature.lobby.LobbyGateHost
import com.torch.launcher.feature.lobby.LobbyHallScreen
import com.torch.launcher.feature.lobby.LobbyScreen
import com.torch.launcher.feature.lobby.SocialEvent
import com.torch.launcher.feature.lobby.SocialViewModel
import com.torch.launcher.feature.manage.ManageScreen
import com.torch.launcher.feature.mod.ModScreen
import com.torch.launcher.feature.netease.BottomWoodBar
import com.torch.launcher.feature.netease.FeedPage
import com.torch.launcher.feature.netease.GameHomePage
import com.torch.launcher.feature.netease.InstanceListPage
import com.torch.launcher.feature.resource.PackScreen
import com.torch.launcher.feature.settings.SettingsScreen
import com.torch.launcher.feature.skin.SkinStealerScreen
import com.torch.launcher.feature.skin.SkinWardrobeScreen
import com.torch.launcher.ui.theme.TorchPalette

private const val TAB_FEED = 0
private const val TAB_FRIENDS = 1
private const val TAB_GAME = 2
private const val TAB_COMMUNITY = 3
private const val TAB_ME = 4

private const val SUB_HALL = 0
private const val SUB_SERVER = 1

/** overlay 的 "head:arg" 形式，解析集中在这里。 */
private data class Route(val head: String, val arg: String) {
    companion object {
        fun parse(raw: String) = Route(raw.substringBefore(':'), raw.substringAfter(':', ""))
    }
}

/** 返回键在 overlay 栈里的上一级。 */
private fun backFrom(raw: String): String {
    val route = Route.parse(raw)
    return when (route.head) {
        "mods", "packs", "crash" -> "detail:${route.arg}"
        "stealer" -> "wardrobe"
        else -> ""
    }
}

@Composable
fun MainScreen(vm: LauncherViewModel = viewModel(), socialVm: SocialViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(TAB_GAME) }
    var overlay by rememberSaveable { mutableStateOf("") }
    var showSaves by rememberSaveable { mutableStateOf(false) }
    var showVersions by rememberSaveable { mutableStateOf(false) }
    var lanSignal by rememberSaveable { mutableIntStateOf(0) }
    var lobbySubTab by rememberSaveable { mutableIntStateOf(SUB_HALL) }
    var showFriends by rememberSaveable { mutableStateOf(false) }
    var currentInvite by remember { mutableStateOf<InviteInfo?>(null) }
    val ctx = LocalContext.current

    fun launch(id: String, quickPlay: String? = null) {
        val intent = Intent(ctx, GameActivity::class.java).putExtra(GameActivity.EXTRA_INSTANCE, id)
        if (quickPlay != null) intent.putExtra(GameActivity.EXTRA_QUICK_PLAY, quickPlay)
        ctx.startActivity(intent)
    }

    BackHandler(
        enabled = overlay.isNotEmpty() || showSaves || showVersions || tab != TAB_GAME,
    ) {
        when {
            showVersions -> showVersions = false
            showSaves -> showSaves = false
            overlay.isNotEmpty() -> overlay = backFrom(overlay)
            else -> tab = TAB_GAME
        }
    }

    LaunchedEffect(Unit) {
        socialVm.events.collect { ev ->
            when (ev) {
                is SocialEvent.InviteReceived -> currentInvite = ev.invite
                is SocialEvent.JoinRoom -> {
                    state.selected?.let { launch(it.id, "${ev.code}:25565") }
                    currentInvite = null
                }
                else -> Unit
            }
        }
    }

    if (overlay.isNotEmpty()) {
        OverlayHost(
            raw = overlay,
            vm = vm,
            onOverlay = { overlay = it },
            onBack = { overlay = "" },
            onLaunch = { launch(it) },
        )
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
                    onAdd = {
                        showSaves = false
                        overlay = "download"
                    },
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

                    TAB_FRIENDS -> LobbyTab(
                        subTab = lobbySubTab,
                        onSubTab = { lobbySubTab = it },
                        onFriends = { showFriends = true },
                        onStayOff = { tab = TAB_FEED },
                        lanSignal = lanSignal,
                        onLaunchWithPort = { hostPort ->
                            // VM 给的是陶瓦本地转发地址 host:port，别再拼端口
                            state.selected?.let { launch(it.id, hostPort) }
                        },
                    )

                    TAB_GAME -> GameHomePage(
                        current = state.selected,
                        onLaunch = {
                            state.selected?.let { instance ->
                                vm.markPlayed(instance)
                                AppGraph.profile.recordPlay()
                                launch(instance.id)
                            }
                        },
                        onOpenDetail = { state.selected?.let { overlay = "detail:${it.id}" } },
                        onSingle = { showSaves = true },
                        onServer = { tab = TAB_FRIENDS },
                        onLan = {
                            tab = TAB_FRIENDS
                            lanSignal++
                        },
                        onNet = { overlay = "download" },
                        onContinue = {
                            state.lastPlayed?.let { instance ->
                                vm.markPlayed(instance)
                                AppGraph.profile.recordPlay()
                                launch(instance.id)
                            }
                        },
                        onOpenWardrobe = { overlay = "wardrobe" },
                        onOpenHost = { overlay = "host" },
                    )

                    TAB_COMMUNITY -> Box(Modifier.statusBarsPadding()) {
                        LayoutMarketScreen(onBack = {}, showBack = false)
                    }

                    else -> Box(Modifier.statusBarsPadding()) {
                        AccountScreen(
                            onBack = {}, showBack = false,
                            onOpenSettings = { overlay = "settings" },
                        )
                    }
                }
            }

            BottomWoodBar(
                selected = tab,
                items = listOf(
                    stringResource(R.string.nt_feed) to Icons.AutoMirrored.Outlined.Article,
                    stringResource(R.string.nt_friends) to Icons.Outlined.People,
                    stringResource(R.string.nt_game) to Icons.Filled.SportsEsports,
                    stringResource(R.string.nt_community) to Icons.Outlined.Widgets,
                    stringResource(R.string.nt_me) to Icons.Outlined.Person,
                ),
                onPick = { tab = it },
            )
        }

        if (showFriends) {
            FriendsScreen(
                onBack = { showFriends = false },
                onJoinRoom = { code ->
                    state.selected?.let { launch(it.id, "$code:25565") }
                    showFriends = false
                },
                vm = socialVm,
            )
        }

        InviteOverlay(
            invite = currentInvite,
            onAccept = { inv ->
                socialVm.respond(inv, true)
                currentInvite = null
            },
            onDecline = { inv ->
                socialVm.respond(inv, false)
                currentInvite = null
            },
        )
    }
}

@Composable
private fun OverlayHost(
    raw: String,
    vm: LauncherViewModel,
    onOverlay: (String) -> Unit,
    onBack: () -> Unit,
    onLaunch: (String) -> Unit,
) {
    val route = Route.parse(raw)
    when (route.head) {
        "detail" -> InstanceDetailScreen(
            instanceId = route.arg,
            onBack = onBack,
            onLaunch = { onLaunch(route.arg) },
            onOpenMods = { onOverlay("mods:${route.arg}") },
            onOpenPacks = { onOverlay("packs:${route.arg}") },
            onOpenCrash = { onOverlay("crash:${route.arg}") },
        )
        "mods" -> ModScreen(route.arg) { onOverlay("detail:${route.arg}") }
        "packs" -> PackScreen(route.arg) { onOverlay("detail:${route.arg}") }
        "crash" -> CrashScreen(route.arg) { onOverlay("detail:${route.arg}") }
        "account" -> AccountScreen(onBack = onBack)
        "layouts" -> LayoutMarketScreen(onBack = onBack)
        "download" -> DiscoverScreen(
            onBack = onBack,
            onCreated = { vm.refreshInstances() },
            showBack = true,
        )
        "settings" -> SettingsScreen(
            onBack = onBack,
            onOpenLayouts = { onOverlay("layouts") },
        )
        "wardrobe" -> SkinWardrobeScreen(
            onBack = onBack,
            onOpenStealer = { onOverlay("stealer") },
        )
        "stealer" -> SkinStealerScreen(onBack = { onOverlay("wardrobe") })
        "host" -> TorchHostScreen(
            javaPath = {
                AppGraph.jre.javaBinaryFor(25)?.absolutePath
                    ?: AppGraph.jre.javaBinaryFor(17)?.absolutePath
            },
            onBack = onBack,
        )
    }
}

@Composable
private fun LobbyTab(
    subTab: Int,
    onSubTab: (Int) -> Unit,
    onFriends: () -> Unit,
    onStayOff: () -> Unit,
    lanSignal: Int,
    onLaunchWithPort: (String) -> Unit,
) {
    Column(Modifier.statusBarsPadding().fillMaxSize()) {
        LobbyTabBar(active = subTab, onPick = onSubTab, onFriends = onFriends)
        Box(Modifier.fillMaxSize().weight(1f)) {
            LobbyGateHost(onStayOff = onStayOff) {
                if (subTab == SUB_HALL) {
                    LobbyHallScreen(onLaunchGame = onLaunchWithPort)
                } else {
                    LobbyScreen(showBack = false, onBack = {}, scanSignal = lanSignal)
                }
            }
        }
    }
}

@Composable
private fun LobbyTabBar(active: Int, onPick: (Int) -> Unit, onFriends: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        TabLabel(stringResource(R.string.lobby_sub_room), active == SUB_HALL) { onPick(SUB_HALL) }
        Spacer(Modifier.size(6.dp))
        TabLabel(stringResource(R.string.lobby_sub_server), active == SUB_SERVER) { onPick(SUB_SERVER) }
        Spacer(Modifier.weight(1f))
        TabLabel(stringResource(R.string.lobby_friends_entry), false, onFriends)
    }
}

@Composable
private fun TabLabel(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = TorchPalette.Wood,
        fontSize = 13.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clickable(onClick = onClick)
            .then(
                if (active) {
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TorchPalette.TabPaper)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                } else {
                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                },
            ),
    )
}
