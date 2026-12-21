package com.torch.launcher.feature.game

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.torch.launcher.R

/**
 * 游戏内悬浮球：游戏运行时挂在画面上的快捷入口。
 *
 * 调度项与 FCL 对齐：虚拟键盘、指针模式、返回启动器。
 * 收起时是一颗可拖动的头像球（启动器图标），点击展开菜单。
 * 挂载在游戏页 Compose 树内，不申请系统悬浮窗权限。
 */
@Composable
fun FloatingBallHost(
    onKeyboard: () -> Unit,
    onToggleGrab: () -> Unit,
    onExit: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var offsetX by remember { mutableStateOf(24f) }
    var offsetY by remember { mutableStateOf(120f) }

    if (expanded) {
        Surface(
            Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        ) {
            Column(Modifier.padding(8.dp)) {
                BallMenuItem(stringResource(R.string.ball_keyboard)) { expanded = false; onKeyboard() }
                BallMenuItem(stringResource(R.string.ball_pointer)) { expanded = false; onToggleGrab() }
                BallMenuItem(stringResource(R.string.ball_exit)) { expanded = false; onExit() }
            }
        }
    } else {
        Box(
            Modifier
                .padding(offsetX.dp, offsetY.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { expanded = true }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, drag ->
                            change.consume()
                            offsetX = (offsetX + drag.x).coerceAtLeast(0f)
                            offsetY = (offsetY + drag.y).coerceAtLeast(0f)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = stringResource(R.string.ball_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
        }
    }
}

@Composable
private fun BallMenuItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}
