package com.torch.launcher.feature.netease

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private data class BannerItem(
    val emoji: String,
    val title: String,
    val subtitle: String,
    val from: Color,
    val to: Color,
    val action: String,
)

@Composable
fun BannerCarousel(
    modifier: Modifier = Modifier,
    onBannerClick: (String) -> Unit = {},
) {
    val items = remember {
        listOf(
            BannerItem("🎁", "每日签到", "连续签到领皮肤碎片", Color(0xFFC2703C), Color(0xFF8A4E22), "checkin"),
            BannerItem("🆕", "版本更新", "最新正式版已就绪", Color(0xFF5B8C3E), Color(0xFF356325), "versions"),
            BannerItem("🌐", "联机大厅", "和朋友一起冒险", Color(0xFF4A76B8), Color(0xFF2B4E84), "server"),
            BannerItem("👕", "皮肤衣柜", "换上你的专属皮肤", Color(0xFF9B5BA8), Color(0xFF673874), "skins"),
        )
    }
    var index by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(4200L)
            index = (index + 1) % items.size
        }
    }

    val item = items[index]
    Box(
        modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, Color(0xFF5C3A22), RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(item.from, item.to)))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    if (dragAmount < -24f) index = (index + 1) % items.size
                    else if (dragAmount > 24f) index = (index - 1 + items.size) % items.size
                }
            }
            .clickable { onBannerClick(item.action) },
    ) {
        AnimatedContent(
            targetState = item,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "banner",
        ) { shown ->
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33FFFFFF)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(shown.emoji, fontSize = 30.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        shown.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        shown.subtitle,
                        color = Color(0xEEFFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items.indices.forEach { i ->
                Box(
                    Modifier
                        .size(if (i == index) 7.dp else 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (i == index) Color.White else Color(0x88FFFFFF)),
                )
            }
        }
    }
}
