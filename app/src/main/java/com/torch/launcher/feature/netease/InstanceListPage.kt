package com.torch.launcher.feature.netease

import com.torch.launcher.ui.theme.TorchPalette

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import com.torch.launcher.core.instance.Instance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardCream = TorchPalette.Paper
private val Ink = TorchPalette.Ink
private val InkSoft = Color(0xFF6B5B45)
private val LaunchGreen = TorchPalette.Grass

@Composable
fun InstanceListPage(
    instances: List<Instance>,
    onLaunch: (Instance) -> Unit,
    onOpen: (Instance) -> Unit,
    onDelete: (Instance) -> Unit,
    onVersions: () -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(CardCream)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.nt_single),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.manage_title),
                fontSize = 13.sp,
                color = Color(0xFF4E8F2E),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onVersions)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
            Text(
                "+",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF4E8F2E),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }

        if (instances.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.nt_no_save),
                        fontSize = 15.sp,
                        color = InkSoft,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.nt_no_save_hint),
                        fontSize = 13.sp,
                        color = InkSoft,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(instances, key = { it.id }) { inst ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFFFFDF6))
                            .border(1.dp, Color(0xFFD9CBA9), RoundedCornerShape(4.dp))
                            .clickable { onOpen(inst) }
                            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF6E8F4A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                inst.displayName.take(1),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                inst.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${inst.versionId} · ${inst.loaderLabel}",
                                fontSize = 12.sp,
                                color = InkSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatPlayed(inst.lastPlayedAt),
                                fontSize = 11.sp,
                                color = Color(0xFF8A7A62),
                            )
                        }
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            stringResource(R.string.manage_delete),
                            Modifier
                                .size(18.dp)
                                .clickable { onDelete(inst) },
                            tint = InkSoft,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .size(width = 64.dp, height = 34.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(LaunchGreen)
                                .border(2.dp, Color(0xFF3F7A2A), RoundedCornerShape(3.dp))
                                .clickable { onLaunch(inst) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.nt_launch),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                style = TextStyle(
                                    shadow = Shadow(Color(0x88000000), Offset(1f, 1f), 2f)
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatPlayed(at: Long): String {
    if (at <= 0L) return ""
    val fmt = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())
    return fmt.format(Date(at))
}
