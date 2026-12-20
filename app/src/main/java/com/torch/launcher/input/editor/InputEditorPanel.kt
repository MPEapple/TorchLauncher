package com.torch.launcher.input.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.torch.launcher.R
import com.torch.launcher.input.GlfwKey
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Group
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.StickFeel
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Timing
import com.torch.launcher.input.model.Widget

@Composable
fun InputEditorPanel(
    layout: Layout,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onLayoutChange: (Layout) -> Unit,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = layout.widget(selectedId.orEmpty())
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var pickingKeyFor by remember { mutableStateOf<Widget.Button?>(null) }

    Column(
        modifier
            .width(EDITOR_WIDTH)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.editor_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.editor_save_as)) }
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(layout.widgets(), key = { it.id }) { w ->
                val isSel = w.id == selectedId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                            RoundedCornerShape(6.dp),
                        )
                        .clickable { onSelect(w.id) }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(typeLabel(w), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(8.dp))
                    Text(w.id, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { deleting = w.id }) {
                        Text(stringResource(R.string.editor_delete), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        selected?.let { w ->
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.editor_section_size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SizeSliders(w) { newBox -> replace(layout, w, box = newBox, onChange = onLayoutChange) }

            if (w is Widget.Button) {
                Text(
                    stringResource(R.string.editor_section_binding),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                BindingEditor(w) { b -> onLayoutChange(layout.replaceWidget(w.id) { copyWithBinding(it, b) }) }
            }

            when (w) {
                is Widget.Stick -> {
                    SectionLabel(stringResource(R.string.prop_shape))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Widget.Stick.Shape.entries.forEach { sh ->
                            FilterChip(
                                selected = w.shape == sh,
                                onClick = { onLayoutChange(layout.replaceWidget(w.id) { w.copy(shape = sh) }) },
                                label = { Text(shapeLabel(sh), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    SectionLabel(stringResource(R.string.prop_deadzone))
                    Slider(
                        value = w.feel.deadZone,
                        onValueChange = { v -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(feel = w.feel.copy(deadZone = v)) }) },
                        valueRange = 0f..0.5f,
                    )
                    SectionLabel(stringResource(R.string.prop_curve))
                    Slider(
                        value = w.feel.responseCurve,
                        onValueChange = { v -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(feel = w.feel.copy(responseCurve = v)) }) },
                        valueRange = 0.5f..3f,
                    )
                }

                is Widget.Slider -> {
                    SectionLabel(stringResource(R.string.prop_orientation))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Widget.Slider.Orientation.entries.forEach { o ->
                            FilterChip(
                                selected = w.orientation == o,
                                onClick = { onLayoutChange(layout.replaceWidget(w.id) { w.copy(orientation = o) }) },
                                label = {
                                    Text(
                                        if (o == Widget.Slider.Orientation.Horizontal) stringResource(R.string.prop_horizontal)
                                        else stringResource(R.string.prop_vertical),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }
                    SectionLabel(stringResource(R.string.prop_slots))
                    Slider(
                        value = w.steps.toFloat(),
                        onValueChange = { v -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(steps = v.toInt()) }) },
                        valueRange = 0f..15f,
                        steps = 14,
                    )
                    BindingEditorRow(w.binding) { b -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(binding = b) }) }
                }

                is Widget.ItemBar -> {
                    SectionLabel(stringResource(R.string.prop_slots))
                    Slider(
                        value = w.slots.toFloat(),
                        onValueChange = { v -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(slots = v.toInt()) }) },
                        valueRange = 1f..9f,
                        steps = 7,
                    )
                }

                is Widget.Touchpad -> {
                    SectionLabel(stringResource(R.string.prop_sensitivity))
                    Slider(
                        value = w.sensitivity,
                        onValueChange = { v -> onLayoutChange(layout.replaceWidget(w.id) { w.copy(sensitivity = v) }) },
                        valueRange = 0.2f..3f,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.prop_invert_y), style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.weight(1f))
                        FilterChip(
                            selected = w.invertY,
                            onClick = { onLayoutChange(layout.replaceWidget(w.id) { w.copy(invertY = !w.invertY) }) },
                            label = { Text(stringResource(R.string.prop_invert_y), style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                else -> Unit
            }
        } ?: Text(
            stringResource(R.string.editor_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AddChip(R.string.editor_add_button) { onLayoutChange(layout.addWidget(newButton(layout))) }
            AddChip(R.string.editor_add_stick) { onLayoutChange(layout.addWidget(newStick(layout, Widget.Stick.Shape.Stick))) }
            AddChip(R.string.editor_add_dpad) { onLayoutChange(layout.addWidget(newStick(layout, Widget.Stick.Shape.DPad))) }
            AddChip(R.string.editor_add_touchpad) { onLayoutChange(layout.addWidget(newTouchpad(layout))) }
            AddChip(R.string.editor_add_slider) { onLayoutChange(layout.addWidget(newSlider(layout))) }
            AddChip(R.string.editor_add_itembar) { onLayoutChange(layout.addWidget(newItemBar(layout))) }
        }
    }

    if (renaming) {
        SaveAsDialog(
            initial = layout.name,
            onDismiss = { renaming = false },
            onConfirm = { name -> onSave(name); renaming = false },
        )
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.editor_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    onLayoutChange(layout.removeWidget(id))
                    onSelect(null)
                    deleting = null
                }) { Text(stringResource(R.string.editor_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    pickingKeyFor?.let { w ->
        KeyPickerDialog(
            onDismiss = { pickingKeyFor = null },
            onPick = { key ->
                onLayoutChange(layout.replaceWidget(w.id) { copyWithBinding(it, Binding.Hold(listOf(key))) })
                pickingKeyFor = null
            },
        )
    }
}

@Composable
private fun SizeSliders(w: Widget, onChange: (Box) -> Unit) {
    val cur = w.box
    Column {
        Text(stringResource(R.string.editor_width, (cur.width as? Dim.Screen)?.value ?: 0f), style = MaterialTheme.typography.labelSmall)
        Slider(
            value = (cur.width as? Dim.Screen)?.value ?: 0.1f,
            onValueChange = { v -> onChange(cur.copy(width = Dim.Screen(v))) },
            valueRange = 0.04f..0.4f,
        )
        Text(stringResource(R.string.editor_height, (cur.height as? Dim.Screen)?.value ?: 0f), style = MaterialTheme.typography.labelSmall)
        Slider(
            value = (cur.height as? Dim.Screen)?.value ?: 0.1f,
            onValueChange = { v -> onChange(cur.copy(height = Dim.Screen(v))) },
            valueRange = 0.04f..0.4f,
        )
    }
}

@Composable
private fun AddChip(label: Int, onClick: () -> Unit) {
    AssistChip(onClick = onClick, label = { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) })
}

@Composable
private fun SaveAsDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_save_as)) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun KeyPickerDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val common = remember {
        listOf(
            GlfwKey.SPACE, GlfwKey.LEFT_SHIFT, GlfwKey.LEFT_CONTROL,
            GlfwKey.E, GlfwKey.Q, GlfwKey.R, GlfwKey.F, GlfwKey.T,
            GlfwKey.ESCAPE, GlfwKey.ENTER, GlfwKey.TAB,
            GlfwKey.NUM_1, GlfwKey.NUM_2, GlfwKey.NUM_3, GlfwKey.NUM_4, GlfwKey.NUM_5,
            GlfwKey.UP, GlfwKey.DOWN, GlfwKey.LEFT, GlfwKey.RIGHT,
            GlfwKey.F1, GlfwKey.F5,
        ) + (GlfwKey.A..GlfwKey.Z).toList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_pick_key)) },
        text = {
            LazyColumn(Modifier.height(KEY_LIST_HEIGHT), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(common) { key ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(key) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    ) { Text(GlfwKey.name(key), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private val EDITOR_WIDTH = 300.dp
private val KEY_LIST_HEIGHT = 320.dp

@Composable
private fun typeLabel(w: Widget): String = stringResource(
    when (w) {
        is Widget.Button -> R.string.widget_button
        is Widget.Stick -> R.string.widget_stick
        is Widget.Touchpad -> R.string.widget_touchpad
        is Widget.Slider -> R.string.widget_slider
        is Widget.ItemBar -> R.string.widget_bar
    }
)

private fun Layout.replaceWidget(id: String, transform: (Widget) -> Widget): Layout = copy(
    groups = groups.map { g ->
        g.copy(widgets = g.widgets.map { if (it.id == id) transform(it) else it })
    },
)

fun replace(layout: Layout, w: Widget, box: Box, onChange: (Layout) -> Unit) {
    onChange(layout.replaceWidget(w.id) { copyWithBox(it, box) })
}

private fun copyWithBinding(w: Widget, b: Binding): Widget = when (w) {
    is Widget.Button -> w.copy(binding = b)
    is Widget.Slider -> w.copy(binding = b)
    else -> w
}

private fun copyWithBox(w: Widget, box: Box): Widget = when (w) {
    is Widget.Button -> w.copy(box = box)
    is Widget.Stick -> w.copy(box = box)
    is Widget.Touchpad -> w.copy(box = box)
    is Widget.Slider -> w.copy(box = box)
    is Widget.ItemBar -> w.copy(box = box)
}

private fun Layout.removeWidget(id: String): Layout = copy(
    groups = groups.map { g -> g.copy(widgets = g.widgets.filterNot { it.id == id }) },
)

private fun Layout.addWidget(w: Widget): Layout = copy(
    groups = groups.map { g ->
        if (g.id == activeGroup) g.copy(widgets = g.widgets + w) else g
    },
)

private fun newId(layout: Layout, prefix: String): String {
    var i = 1
    while (layout.widget(prefix + i) != null) i++
    return prefix + i
}

private fun newSlider(layout: Layout) = Widget.Slider(
    id = newId(layout, "slider"),
    box = Box(Dim.Screen(0.3f), Dim.Screen(0.86f), Dim.Screen(0.4f), Dim.Screen(0.08f)),
    style = Style.Default,
    orientation = Widget.Slider.Orientation.Horizontal,
    binding = Binding.Hold(listOf(GlfwKey.LEFT_CONTROL)),
)

private fun newItemBar(layout: Layout) = Widget.ItemBar(
    id = newId(layout, "bar"),
    box = Box(Dim.Screen(0.2f), Dim.Screen(0.9f), Dim.Screen(0.6f), Dim.Screen(0.07f)),
    style = Style.Padded,
    slots = 9,
)

private fun newButton(layout: Layout) = Widget.Button(
    id = newId(layout, "btn"),
    box = Box(Dim.Screen(0.5f), Dim.Screen(0.4f), Dim.Screen(0.12f), Dim.Screen(0.12f)),
    style = Style.Default,
    timing = Timing(),
    label = "",
    icon = "●",
    binding = Binding.Hold(listOf(GlfwKey.SPACE)),
)

private fun newStick(layout: Layout, shape: Widget.Stick.Shape) = Widget.Stick(
    id = newId(layout, "stick"),
    box = Box(Dim.Screen(0.05f), Dim.Screen(0.6f), Dim.Screen(0.3f), Dim.Screen(0.3f)),
    style = Style(fill = 0x22FFFFFF, stroke = 0x55FFFFFF),
    feel = StickFeel(),
    shape = shape,
    axisKeys = Widget.AxisKeys(
        positive = listOf(GlfwKey.S, GlfwKey.D),
        negative = listOf(GlfwKey.W, GlfwKey.A),
    ),
)

private fun newTouchpad(layout: Layout) = Widget.Touchpad(
    id = newId(layout, "pad"),
    box = Box(Dim.Screen(0.4f), Dim.Screen(0.15f), Dim.Screen(0.55f), Dim.Screen(0.7f)),
    style = Style.Padded,
)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun BindingEditor(base: Widget.Button, onChange: (Binding) -> Unit) {
    BindingEditorRow(base.binding, onChange)
}

@Composable
private fun BindingEditorRow(current: Binding, onChange: (Binding) -> Unit) {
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

private enum class ActionKind { HOLD, TAP, RAPID, TOGGLE, TEXT, COMMAND, CURSOR, KEYBOARD, MENU, SCREENSHOT, HIDE }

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
private fun actionName(kind: ActionKind): String = stringResource(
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
private fun actionLabel(b: Binding): String {
    val kind = kindOf(b)
    val base = actionName(kind)
    val keys = keysOf(b)
    return if (keys.isEmpty()) base else "$base ${keys.joinToString("+") { GlfwKey.name(it) }}"
}

@Composable
private fun shapeLabel(shape: Widget.Stick.Shape): String = stringResource(
    when (shape) {
        Widget.Stick.Shape.Stick -> R.string.shape_stick
        Widget.Stick.Shape.DPad -> R.string.shape_dpad
        Widget.Stick.Shape.RockerHorizontal -> R.string.shape_rocker_h
        Widget.Stick.Shape.RockerVertical -> R.string.shape_rocker_v
    }
)
