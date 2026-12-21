package com.torch.launcher.feature.netease

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.torch.launcher.R
import com.torch.launcher.core.instance.Instance
import com.torch.launcher.ui.theme.TorchPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PlankDark = TorchPalette.WoodEdge
private val PlankFace = Color(0xFF8A6242)
private val PlankEdge = Color(0xFFC79A63)
private val CardCream = TorchPalette.Paper
private val LaunchGreen = TorchPalette.Grass
private val WoodBar = Color(0xFF4B3621)
private val LabelRed = Color(0xFFD2453B)

private val PlankText = TextStyle(
    fontSize = 17.sp,
    fontWeight = FontWeight.Bold,
    color = Color.White,
    textAlign = TextAlign.Center,
    shadow = Shadow(Color(0x99000000), Offset(1.5f, 2f), 2f),
)

@Composable
fun GameHomePage(
    current: Instance?,
    onLaunch: () -> Unit,
    onOpenDetail: () -> Unit,
    onSingle: () -> Unit,
    onServer: () -> Unit,
    onLan: () -> Unit,
    onNet: () -> Unit,
    onContinue: () -> Unit,
    onOpenWardrobe: () -> Unit = {},
    onOpenHost: () -> Unit = {},
) {

    val vault = com.torch.launcher.core.AppGraph.skinVault
    val selection by vault.selection.collectAsStateWithLifecycle()
    val skinPath = vault.resolvedPath()
    val builtinRes = selection.builtinRes.takeIf { it != 0 }
        ?: R.drawable.nt_steve_skin

    val builtinCape = if (builtinRes == R.drawable.nt_skin_jdk21) R.drawable.nt_cape_jdk21 else null

    val actions = remember { CharacterActions() }
    var showInteract by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(CardCream)) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val w = maxWidth
            val h = maxHeight

            Image(
                painterResource(R.drawable.bg_village),
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )

            MainScreenCharacter(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 62.dp)
                    .size(width = 158.dp, height = 232.dp),
                actions = actions,
                skinRes = builtinRes,
                capeRes = if (skinPath == null) builtinCape else null,
                showActionBar = false,
                onCharacterClick = { showInteract = true },
                skinPath = skinPath,
            )

            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 10.dp)
                    .clickable { onOpenWardrobe() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(58.dp)
                        .background(Color(0xFF8B5E3C), RoundedCornerShape(7.dp))
                        .border(3.dp, Color(0xFF5C3A22), RoundedCornerShape(7.dp))
                        .padding(3.dp)
                        .background(Color(0xFF6E4526), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Person,
                        null,
                        Modifier.size(36.dp),
                        tint = Color(0xFFF0E3C8),
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    stringResource(R.string.nt_skin),
                    fontSize = 11.sp,
                    color = TorchPalette.PaperLight,
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(1f, 1f), 2f)),
                )
                Text(
                    skinPath?.let {
                        com.torch.launcher.core.AppGraph.skinVault.list().firstOrNull { e -> e.path == it }?.name
                    } ?: stringResource(
                        if (builtinRes == R.drawable.nt_skin_jdk21) R.string.nt_skin_cloak
                        else R.string.nt_skin_steve,
                    ),
                    fontSize = 9.sp,
                    color = Color(0xFFE8F4D0),
                    maxLines = 1,
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(1f, 1f), 2f)),
                )
            }

            if (showInteract) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color(0x8C000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { showInteract = false },
                )
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .width(276.dp)
                        .background(CardCream, RoundedCornerShape(10.dp))
                        .border(3.dp, PlankDark, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.nt_interact_title),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TorchPalette.Ink,
                        )
                        Text(
                            stringResource(R.string.action_close),
                            fontSize = 13.sp,
                            color = TorchPalette.InkSoft,
                            modifier = Modifier.clickable { showInteract = false },
                        )
                    }
                    Text(
                        stringResource(R.string.nt_interact_action),
                        fontSize = 11.sp,
                        color = Color(0xFF7A6A50),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        InteractTile(stringResource(R.string.nt_interact_jump), false, Modifier.weight(1f)) {
                            actions.jump()
                        }
                        InteractTile(
                            stringResource(
                                if (actions.waving) R.string.nt_interact_wave_stop
                                else R.string.nt_interact_wave,
                            ),
                            actions.waving, Modifier.weight(1f),
                        ) { actions.toggleWave() }
                        InteractTile(stringResource(R.string.nt_interact_spin), false, Modifier.weight(1f)) {
                            actions.spin()
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        InteractTile(
                            stringResource(
                                if (actions.running) R.string.nt_interact_run_stop
                                else R.string.nt_interact_run,
                            ),
                            actions.running, Modifier.weight(1f),
                        ) { actions.toggleRun() }
                        InteractTile(
                            stringResource(
                                if (actions.squatting) R.string.nt_interact_squat_stop
                                else R.string.nt_interact_squat,
                            ),
                            actions.squatting, Modifier.weight(1f),
                        ) { actions.toggleSquat() }
                        InteractTile(stringResource(R.string.nt_interact_idle), false, Modifier.weight(1f)) {
                            actions.resetPose()
                        }
                    }
                    Text(
                        stringResource(R.string.nt_interact_look),
                        fontSize = 11.sp,
                        color = Color(0xFF7A6A50),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        InteractTile(stringResource(R.string.nt_interact_skin), false, Modifier.weight(1f)) {
                            showInteract = false
                            onOpenWardrobe()
                        }
                        InteractTile(stringResource(R.string.nt_interact_host), false, Modifier.weight(1f)) {
                            showInteract = false
                            onOpenHost()
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (current != null && current.lastPlayedAt > 0L) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .size(width = w * 0.56f, height = 46.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(LaunchGreen)
                        .border(2.dp, Color(0xFF3F7A2A), RoundedCornerShape(4.dp))
                        .clickable(onClick = onContinue),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.nt_continue),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        style = TextStyle(shadow = Shadow(Color(0x88000000), Offset(1f, 1f), 2f)),
                    )
                }
            }
        }

        EntryCards(
            onSingle = onSingle,
            onServer = onServer,
            onLan = onLan,
            onNet = onNet,
        )

        if (current != null && current.lastPlayedAt > 0L) {
            LastPlayedBar(current = current, onLaunch = onLaunch, onOpenDetail = onOpenDetail)
        }
    }
}

@Composable
private fun EntryCards(
    onSingle: () -> Unit,
    onServer: () -> Unit,
    onLan: () -> Unit,
    onNet: () -> Unit,
) {
    val entries = listOf(
        R.drawable.nt_btn_single to onSingle,
        R.drawable.nt_btn_rent to onServer,
        R.drawable.nt_btn_lan to onLan,
        R.drawable.nt_btn_net to onNet,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(CardCream)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        entries.forEach { (res, action) ->
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "entryScale")
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(0.8356f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = if (pressed) 0.88f else 1f
                    }
                    .clickable(interactionSource = interaction, indication = null, onClick = action),
            ) {
                Image(
                    painter = painterResource(res),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun LastPlayedBar(current: Instance?, onLaunch: () -> Unit, onOpenDetail: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(CardCream)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(82.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF2B2B2B))
                .clickable(onClick = onOpenDetail),
        ) {

            Image(
                painterResource(R.drawable.bg_village),
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Text(
                stringResource(R.string.nt_last_play),
                fontSize = 9.sp,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .background(LabelRed)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f).clickable(onClick = onOpenDetail)) {
            Text(
                current?.displayName ?: stringResource(R.string.nt_no_save),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TorchPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                current?.let { "${it.versionId} · ${it.loaderLabel}" }
                    ?: stringResource(R.string.nt_no_save_hint),
                fontSize = 12.sp,
                color = Color(0xFF6B5B45),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                current?.let { formatTime(it.lastPlayedAt) } ?: "",
                fontSize = 11.sp,
                color = Color(0xFF8A7A62),
            )
        }

        Box(
            Modifier
                .size(width = 78.dp, height = 40.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (current != null) LaunchGreen else Color(0xFFBDB6A6))
                .border(
                    2.dp,
                    if (current != null) Color(0xFF3F7A2A) else Color(0xFF9E9784),
                    RoundedCornerShape(3.dp),
                )
                .clickable(enabled = current != null, onClick = onLaunch),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.nt_launch),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                style = TextStyle(shadow = Shadow(Color(0x88000000), Offset(1f, 1f), 2f)),
            )
        }
    }
}

private fun formatTime(at: Long): String {
    if (at <= 0L) return ""
    val fmt = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())
    return fmt.format(Date(at))
}

@Composable
fun BottomWoodBar(
    selected: Int,
    items: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>,
    onPick: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(WoodBar).navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEachIndexed { index, item ->
                val active = index == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onPick(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        item.second,
                        item.first,
                        Modifier.size(if (active) 22.dp else 20.dp),
                        tint = if (active) Color(0xFF9BE84F) else Color(0xFFD8CBB4),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.first,
                        fontSize = 10.sp,
                        color = if (active) Color(0xFF9BE84F) else Color(0xFFD8CBB4),
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractTile(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) TorchPalette.Grass else Color(0xFFCDB891))
            .border(1.dp, if (active) Color(0xFF3F7A2A) else Color(0xFFA8906A), RoundedCornerShape(5.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) Color.White else TorchPalette.Ink,
        )
    }
}
