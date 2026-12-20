package com.torch.launcher.feature.netease

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import androidx.compose.ui.unit.sp
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.profile.CheckInResult
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun CheckInSheet(onDismiss: () -> Unit) {
    val profile = AppGraph.profile
    var result by remember { mutableStateOf<CheckInResult?>(null) }
    val streak = if (result?.success == true) result!!.streak else profile.streak()
    val coins = if (result?.success == true) result!!.coins else profile.coins()
    val signed = profile.checkedToday() || result?.success == true
    val signedDates = remember(result) { profile.checkInDates(7) }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF6EFD9))
            .border(3.dp, Color(0xFF5E3D1F), RoundedCornerShape(14.dp))
            .padding(20.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("每日签到", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3A2E20))
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("连续签到 $streak 天 · ", fontSize = 13.sp, color = Color(0xFF8A6A42))
                Image(
                    painter = painterResource(R.drawable.ic_gem),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text("$coins 碎片", fontSize = 13.sp, color = Color(0xFF8A6A42))
            }

            Spacer(Modifier.height(16.dp))

            val cal = Calendar.getInstance()
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val dayLabel = SimpleDateFormat("E", Locale.CHINESE)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in 6 downTo 0) {
                    val c = cal.clone() as Calendar
                    c.add(Calendar.DAY_OF_YEAR, -i)
                    val key = fmt.format(c.time)
                    val done = key in signedDates
                    val isToday = i == 0
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            dayLabel.format(c.time),
                            fontSize = 10.sp,
                            color = Color(0xFF8A7A62),
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (done) Color(0xFF67B33F) else Color(0xFFE0D3B4))
                                .border(
                                    2.dp,
                                    if (isToday) Color(0xFFD2453B) else Color(0xFFB49A72),
                                    RoundedCornerShape(6.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (done) "✓" else c.get(Calendar.DAY_OF_MONTH).toString(),
                                color = if (done) Color.White else Color(0xFF6B5B45),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            when {
                result?.success == true -> {
                    Text(
                        "签到成功！+${result!!.reward} 碎片",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF3F7A2A),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("收下", fontSize = 14.sp, color = Color(0xFF8A6A42), modifier = Modifier.clickable(onClick = onDismiss))
                }
                signed -> {
                    Text("今天已签到，明天再来吧", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3F7A2A))
                    Spacer(Modifier.height(10.dp))
                    Text("关闭", fontSize = 14.sp, color = Color(0xFF8A6A42), modifier = Modifier.clickable(onClick = onDismiss))
                }
                else -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF67B33F))
                            .border(2.dp, Color(0xFF3F7A2A), RoundedCornerShape(5.dp))
                            .clickable { result = profile.checkIn() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("签到领奖", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
