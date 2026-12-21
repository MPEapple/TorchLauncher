package com.torch.launcher.input.store

import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Group
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Widget
import java.util.UUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object FclLayout {

    private const val CANVAS = 1000f

    fun looksLikeFcl(root: JsonObject): Boolean =
        root.containsKey("viewGroups") && root.containsKey("buttonStyles")

    fun read(name: String, root: JsonObject): Layout {
        val styles = root.array("buttonStyles").mapNotNull { it.objectOrNull() }
            .associate { s ->
                val styleName = s.str("name").orEmpty()
                styleName to Style(
                    fill = s.color("fillColor", 0x33FFFFFF.toInt()),
                    pressedFill = s.color("fillColorPressed", 0x66FFFFFF.toInt()),
                    stroke = s.color("strokeColor", 0x88FFFFFF.toInt()),
                    corners = com.torch.launcher.input.model.Corners.all(
                        s.float("cornerRadius", 10f).coerceAtLeast(0f)
                    ),
                    textColor = s.color("textColor", 0xFFFFFFFF.toInt()),
                    textSizeDp = s.float("textSize", 12f),
                    strokeWidthDp = s.float("strokeWidth", 1.5f),
                )
            }

        val groups = root.array("viewGroups").mapNotNull { g ->
            val group = g.objectOrNull() ?: return@mapNotNull null
            val groupName = group.str("name").orEmpty().ifBlank { "布局" }
            val id = group.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() }
            val visibility = when (group.str("visibility")?.uppercase()) {
                "INVISIBLE" -> Widget.Visibility.InMenu
                else -> Widget.Visibility.Always
            }

            val widgets = mutableListOf<Widget>()
            group.array("buttonList").forEach { b ->
                val btn = b.objectOrNull() ?: return@forEach
                widgets += button(btn, id, styles, visibility)
            }
            group.array("directionList").forEach { d ->
                val dir = d.objectOrNull() ?: return@forEach
                widgets += direction(dir, id, styles, visibility)
            }

            Group(id, groupName, widgets)
        }.ifEmpty { listOf(Group(Group.MAIN, "布局", emptyList())) }

        return Layout(
            name = name,
            groups = groups,
            activeGroup = groups.first().id,
        )
    }

    private fun button(
        obj: JsonObject,
        groupId: String,
        styles: Map<String, Style>,
        visibility: Widget.Visibility,
    ): Widget.Button {
        val style = styles[obj.str("style").orEmpty()] ?: Style.Default
        val base = obj["baseInfo"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val press = obj["event"]?.let { runCatching { it.jsonObject }.getOrNull() }
            ?.get("pressEvent")?.let { runCatching { it.jsonObject }.getOrNull() }

        val keys = press?.array("outputKeycodes")?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()
        val autoKeep = press?.bool("autoKeep") ?: false
        val text = obj.str("outputText").orEmpty()
        val input = press?.bool("input") == true || press?.bool("quickInput") == true
        val openMenu = press?.bool("openMenu") == true

        val binding = when {
            openMenu -> Binding.Menu
            input -> Binding.Keyboard
            text.isNotBlank() -> Binding.Text(text)
            keys.isEmpty() -> Binding.Hold(emptyList())
            autoKeep -> Binding.Hold(keys)
            else -> Binding.Tap(keys)
        }

        return Widget.Button(
            id = obj.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() },
            box = box(base),
            style = style,
            group = groupId,
            visible = visibility,
            label = obj.str("text").orEmpty(),
            binding = binding,
        )
    }

    private fun direction(
        obj: JsonObject,
        groupId: String,
        styles: Map<String, Style>,
        visibility: Widget.Visibility,
    ): Widget.Stick {
        val style = styles[obj.str("style").orEmpty()] ?: Style.Padded
        val base = obj["baseInfo"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val press = obj["event"]?.let { runCatching { it.jsonObject }.getOrNull() }
            ?.get("pressEvent")?.let { runCatching { it.jsonObject }.getOrNull() }

        val keys = press?.array("outputKeycodes")?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()

        return Widget.Stick(
            id = obj.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() },
            box = box(base),
            style = style,
            group = groupId,
            visible = visibility,
            dpadKeys = keys.take(4),
            shape = Widget.Stick.Shape.DPad,
        )
    }

    private fun box(base: JsonObject?): Box {
        if (base == null) return Box()
        val absolute = base.str("sizeType").equals("ABSOLUTE", true)
        val x = base.float("xPosition", 0f)
        val y = base.float("yPosition", 0f)
        val w = base.float("absoluteWidth", 120f)
        val h = base.float("absoluteHeight", 120f)

        return if (absolute) {
            Box(
                x = Dim.Percent((x / CANVAS).coerceIn(0f, 1f)),
                y = Dim.Percent((y / CANVAS).coerceIn(0f, 1f)),
                width = Dim.Dp(w),
                height = Dim.Dp(h),
            )
        } else {
            Box(
                x = Dim.Percent((x / CANVAS).coerceIn(0f, 1f)),
                y = Dim.Percent((y / CANVAS).coerceIn(0f, 1f)),
                width = Dim.Percent((w / CANVAS).coerceIn(0.02f, 1f)),
                height = Dim.Percent((h / CANVAS).coerceIn(0.02f, 1f)),
            )
        }
    }

    private fun JsonObject.array(key: String): List<kotlinx.serialization.json.JsonElement> =
        (this[key] as? JsonArray)?.toList() ?: emptyList()

    private fun kotlinx.serialization.json.JsonElement.objectOrNull(): JsonObject? =
        runCatching { jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    private fun JsonObject.float(key: String, fallback: Float): Float =
        str(key)?.toFloatOrNull() ?: fallback

    private fun JsonObject.bool(key: String): Boolean =
        str(key)?.toBooleanStrictOrNull() ?: false

    private fun JsonObject.color(key: String, fallback: Int): Int {
        val raw = str(key) ?: return fallback
        return raw.toLongOrNull()?.toInt() ?: raw.toIntOrNull() ?: fallback
    }
}
