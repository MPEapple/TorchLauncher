package com.torch.launcher.input.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Widget

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun BindingEditor(base: Widget.Button, onChange: (Binding) -> Unit) {
    BindingEditorRow(base.binding, onChange)
}

@Composable
internal fun BindingEditorRow(current: Binding, onChange: (Binding) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var draft by remember(current) {
        mutableStateOf(
            when (current) {
                is Binding.Text -> current.content
                is Binding.Command -> current.text
                else -> ""
            }
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            AssistChip(onClick = { menu = true }, label = { Text(actionLabel(current)) })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                ACTION_ORDER.forEach { kind ->
                    DropdownMenuItem(
                        text = { Text(actionName(kind)) },
                        onClick = {
                            onChange(convert(current, kind))
                            menu = false
                        },
                    )
                }
            }
        }
        if (current is Binding.Hold || current is Binding.Tap || current is Binding.Rapid || current is Binding.Toggle) {
            Spacer(Modifier.width(6.dp))
            AssistChip(
                onClick = { picking = true },
                label = {
                    val keys = keysOf(current)
                    Text(if (keys.isEmpty()) stringResource(R.string.editor_binding_keys) else keys.joinToString("+") { GlfwKey.name(it) })
                },
            )
        }
    }

    when (current) {
        is Binding.Text, is Binding.Command -> {
            val hint = if (current is Binding.Command) R.string.binding_command_hint else R.string.binding_text_hint
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(stringResource(hint), style = MaterialTheme.typography.bodySmall) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                textStyle = MaterialTheme.typography.bodySmall,
            )
            TextButton(
                onClick = {
                    onChange(
                        if (current is Binding.Command) current.copy(text = draft)
                        else Binding.Text(draft)
                    )
                },
            ) { Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelSmall) }
        }

        else -> Unit
    }

    if (picking) {
        KeyPickerDialog(onDismiss = { picking = false }, onPick = { key ->
            onChange(withKeys(current, keysOf(current) + key))
            picking = false
        })
    }
}

internal enum class ActionKind { HOLD, TAP, RAPID, TOGGLE, TEXT, COMMAND, CURSOR, KEYBOARD, MENU, SCREENSHOT, HIDE }

private val ACTION_ORDER = listOf(
    ActionKind.HOLD, ActionKind.TAP, ActionKind.RAPID, ActionKind.TOGGLE,
    ActionKind.TEXT, ActionKind.COMMAND, ActionKind.CURSOR, ActionKind.KEYBOARD,
    ActionKind.MENU, ActionKind.SCREENSHOT, ActionKind.HIDE,
)

private fun kindOf(b: Binding): ActionKind = when (b) {
    is Binding.Hold -> ActionKind.HOLD
    is Binding.Tap -> ActionKind.TAP
    is Binding.Rapid -> ActionKind.RAPID
    is Binding.Toggle -> ActionKind.TOGGLE
    is Binding.Text -> ActionKind.TEXT
    is Binding.Command -> ActionKind.COMMAND
    Binding.CursorMode -> ActionKind.CURSOR
    Binding.Keyboard -> ActionKind.KEYBOARD
    Binding.Menu -> ActionKind.MENU
    Binding.Screenshot -> ActionKind.SCREENSHOT
    Binding.HideOverlay -> ActionKind.HIDE
    else -> ActionKind.HOLD
}

private fun keysOf(b: Binding): List<Int> = when (b) {
    is Binding.Hold -> b.keys
    is Binding.Tap -> b.keys
    is Binding.Rapid -> b.keys
    is Binding.Toggle -> b.keys
    else -> emptyList()
}

private fun withKeys(b: Binding, keys: List<Int>): Binding = when (b) {
    is Binding.Tap -> b.copy(keys = keys)
    is Binding.Rapid -> b.copy(keys = keys)
    is Binding.Toggle -> Binding.Toggle(keys)
    else -> Binding.Hold(keys)
}

private fun convert(b: Binding, kind: ActionKind): Binding = when (kind) {
    ActionKind.HOLD -> Binding.Hold(keysOf(b))
    ActionKind.TAP -> Binding.Tap(keysOf(b))
    ActionKind.RAPID -> Binding.Rapid(keysOf(b))
    ActionKind.TOGGLE -> Binding.Toggle(keysOf(b))
    ActionKind.TEXT -> Binding.Text((b as? Binding.Text)?.content ?: "")
    ActionKind.COMMAND -> Binding.Command((b as? Binding.Command)?.text ?: "")
    ActionKind.CURSOR -> Binding.CursorMode
    ActionKind.KEYBOARD -> Binding.Keyboard
    ActionKind.MENU -> Binding.Menu
    ActionKind.SCREENSHOT -> Binding.Screenshot
    ActionKind.HIDE -> Binding.HideOverlay
}

@Composable
internal fun actionName(kind: ActionKind): String = stringResource(
    when (kind) {
        ActionKind.HOLD -> R.string.binding_hold
        ActionKind.TAP -> R.string.binding_tap
        ActionKind.RAPID -> R.string.binding_rapid
        ActionKind.TOGGLE -> R.string.binding_toggle
        ActionKind.TEXT -> R.string.binding_text
        ActionKind.COMMAND -> R.string.binding_command
        ActionKind.CURSOR -> R.string.binding_cursor
        ActionKind.KEYBOARD -> R.string.binding_keyboard
        ActionKind.MENU -> R.string.binding_menu
        ActionKind.SCREENSHOT -> R.string.binding_screenshot
        ActionKind.HIDE -> R.string.binding_hide
    }
)

@Composable
internal fun actionLabel(b: Binding): String {
    val kind = kindOf(b)
    val base = actionName(kind)
    val keys = keysOf(b)
    return if (keys.isEmpty()) base else "$base ${keys.joinToString("+") { GlfwKey.name(it) }}"
}

@Composable
internal fun shapeLabel(shape: Widget.Stick.Shape): String = stringResource(
    when (shape) {
        Widget.Stick.Shape.Stick -> R.string.shape_stick
        Widget.Stick.Shape.DPad -> R.string.shape_dpad
        Widget.Stick.Shape.RockerHorizontal -> R.string.shape_rocker_h
        Widget.Stick.Shape.RockerVertical -> R.string.shape_rocker_v
    }
)
