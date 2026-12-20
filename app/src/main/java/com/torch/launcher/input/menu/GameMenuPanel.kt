package com.torch.launcher.input.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.store.PresetLayouts

@Composable
fun GameMenuPanel(
    layout: Layout,
    savedLayouts: List<String>,
    onPickSaved: (String) -> Unit,
    onResume: () -> Unit,
    onEditLayout: () -> Unit,
    onPickLayout: (Layout) -> Unit,
    onScreenshot: () -> Unit,
    onExit: () -> Unit,
    lookSensitivity: Float,
    onLookSensitivity: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sens by remember(lookSensitivity) { mutableFloatStateOf(lookSensitivity) }

    Column(
        modifier
            .width(MENU_WIDTH)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.menu_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

        Button(
            onClick = onResume,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.menu_resume)) }

        HorizontalDivider()

        Text(stringResource(R.string.menu_layout), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PresetLayouts.all().forEach { (name, factory) ->
                FilterChip(
                    selected = layout.name == name,
                    onClick = { onPickLayout(factory()) },
                    label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        if (savedLayouts.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                savedLayouts.forEach { name ->
                    FilterChip(
                        selected = layout.name == name,
                        onClick = { onPickSaved(name) },
                        label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
        OutlinedButton(onClick = onEditLayout, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.editor_title))
        }

        HorizontalDivider()

        Text(stringResource(R.string.menu_sensitivity, sens), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = sens,
            onValueChange = { v -> sens = v; onLookSensitivity(v) },
            valueRange = SENS_MIN..SENS_MAX,
        )

        HorizontalDivider()

        OutlinedButton(onClick = onScreenshot, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.menu_screenshot))
        }
        TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.menu_exit), color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(20.dp))
    }
}

private val MENU_WIDTH = 260.dp
private const val SENS_MIN = 0.4f
private const val SENS_MAX = 3.0f
