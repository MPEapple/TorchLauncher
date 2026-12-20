package com.torch.launcher.input.store

import com.torch.launcher.core.AppJsonPretty
import com.torch.launcher.input.model.Binding
import com.torch.launcher.input.model.Box
import com.torch.launcher.input.model.Corners
import com.torch.launcher.input.model.Dim
import com.torch.launcher.input.model.Group
import com.torch.launcher.input.model.Layout
import com.torch.launcher.input.model.StickFeel
import com.torch.launcher.input.model.Style
import com.torch.launcher.input.model.Timing
import com.torch.launcher.input.model.Widget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

object LayoutCodec {

    private val json = AppJsonPretty

    fun encode(layout: Layout): String = buildJsonObject {
        put("v", layout.version)
        put("name", layout.name)
        put("active", layout.activeGroup)
        put("hideInMenu", layout.hideInMenu)
        put("groups", buildJsonArray {
            layout.groups.forEach { g ->
                add(buildJsonObject {
                    put("id", g.id)
                    put("name", g.name)
                    put("widgets", buildJsonArray { g.widgets.forEach { add(encodeWidget(it)) } })
                })
            }
        })
    }.let { json.encodeToString(JsonElement.serializer(), it) }

    fun decode(text: String): Layout {
        val root = json.parseToJsonElement(text).jsonObject
        val groups = root["groups"]?.jsonArray?.map { el ->
            val o = el.jsonObject
            Group(
                id = o.str("id") ?: Group.MAIN,
                name = o.str("name") ?: "",
                widgets = o["widgets"]?.jsonArray?.mapNotNull { decodeWidget(it.jsonObject) } ?: emptyList(),
            )
        } ?: emptyList()

        return Layout(
            name = root.str("name") ?: "未命名",
            version = root["v"]?.jsonPrimitive?.int ?: Layout.CURRENT_VERSION,
            groups = groups.ifEmpty { listOf(Group(Group.MAIN, "默认", emptyList())) },
            activeGroup = root.str("active") ?: Group.MAIN,
            hideInMenu = root["hideInMenu"]?.jsonPrimitive?.boolean ?: true,
        )
    }

    private fun encodeWidget(w: Widget): JsonObject = buildJsonObject {
        put("id", w.id)
        put("z", w.z)
        put("group", w.group)
        put("visible", w.visible.name)
        put("box", encodeBox(w.box))
        put("style", encodeStyle(w.style))
        put("timing", encodeTiming(w.timing))
        when (w) {
            is Widget.Button -> {
                put("type", "button")
                put("label", w.label)
                put("icon", w.icon)
                put("iconScale", w.iconScale)
                put("textScale", w.textScale)
                put("binding", encodeBinding(w.binding))
            }
            is Widget.Stick -> {
                put("type", "stick")
                put("shape", w.shape.name)
                put("feel", buildJsonObject {
                    put("deadZone", w.feel.deadZone)
                    put("sprintThreshold", w.feel.sprintThreshold)
                    put("responseCurve", w.feel.responseCurve)
                    put("follow", w.feel.follow.name)
                    put("sneakScale", w.feel.sneakScale)
                })
                put("dpad", ints(w.dpadKeys))
                put("axisPos", ints(w.axisKeys.positive))
                put("axisNeg", ints(w.axisKeys.negative))
                put("sneakKey", w.sneakKey)
                put("sprintKey", w.sprintKey)
            }
            is Widget.Touchpad -> {
                put("type", "touchpad")
                put("sensitivity", w.sensitivity)
                put("acceleration", w.acceleration)
                put("invertY", w.invertY)
                put("holdLeft", w.holdLeftButton)
            }
            is Widget.Slider -> {
                put("type", "slider")
                put("orientation", w.orientation.name)
                put("steps", w.steps)
                put("binding", encodeBinding(w.binding))
            }
            is Widget.ItemBar -> {
                put("type", "itembar")
                put("slots", w.slots)
                put("keyBase", w.keyBase)
            }
        }
    }

    private fun decodeWidget(o: JsonObject): Widget? {
        val id = o.str("id") ?: return null
        val box = o["box"]?.jsonObject?.let(::decodeBox) ?: Box()
        val style = o["style"]?.jsonObject?.let(::decodeStyle) ?: Style.Default
        val timing = o["timing"]?.jsonObject?.let(::decodeTiming) ?: Timing()
        val group = o.str("group") ?: Group.MAIN
        val visible = runCatching {
            Widget.Visibility.valueOf(o.str("visible") ?: "Always")
        }.getOrDefault(Widget.Visibility.Always)
        val z = o["z"]?.jsonPrimitive?.int ?: 0

        return when (o.str("type")) {
            "button" -> Widget.Button(
                id = id, box = box, style = style, timing = timing, group = group,
                visible = visible, z = z,
                label = o.str("label") ?: "",
                icon = o.str("icon") ?: "",
                iconScale = o["iconScale"]?.jsonPrimitive?.float ?: 0.5f,
                textScale = o["textScale"]?.jsonPrimitive?.float ?: 0.34f,
                binding = o["binding"]?.jsonObject?.let(::decodeBinding) ?: Binding.Hold(emptyList()),
            )
            "stick" -> {
                val f = o["feel"]?.jsonObject
                Widget.Stick(
                    id = id, box = box, style = style, timing = timing, group = group,
                    visible = visible, z = z,
                    shape = runCatching {
                        Widget.Stick.Shape.valueOf(o.str("shape") ?: "Stick")
                    }.getOrDefault(Widget.Stick.Shape.Stick),
                    feel = StickFeel(
                        deadZone = f?.get("deadZone")?.jsonPrimitive?.float ?: 0.12f,
                        sprintThreshold = f?.get("sprintThreshold")?.jsonPrimitive?.float ?: 0.98f,
                        responseCurve = f?.get("responseCurve")?.jsonPrimitive?.float ?: 1.4f,
                        follow = runCatching {
                            StickFeel.Follow.valueOf(f?.get("follow")?.jsonPrimitive?.content ?: "SelfCenter")
                        }.getOrDefault(StickFeel.Follow.SelfCenter),
                    ),
                    dpadKeys = o["dpad"]?.let(::intsOf) ?: emptyList(),
                    axisKeys = Widget.AxisKeys(
                        positive = o["axisPos"]?.let(::intsOf) ?: emptyList(),
                        negative = o["axisNeg"]?.let(::intsOf) ?: emptyList(),
                    ),
                    sneakKey = o["sneakKey"]?.jsonPrimitive?.int ?: -1,
                    sprintKey = o["sprintKey"]?.jsonPrimitive?.int ?: -1,
                )
            }
            "touchpad" -> Widget.Touchpad(
                id = id, box = box, style = style, timing = timing, group = group,
                visible = visible, z = z,
                sensitivity = o["sensitivity"]?.jsonPrimitive?.float ?: 1.2f,
                acceleration = o["acceleration"]?.jsonPrimitive?.float ?: 0f,
                invertY = o["invertY"]?.jsonPrimitive?.boolean ?: false,
                holdLeftButton = o["holdLeft"]?.jsonPrimitive?.boolean ?: false,
            )
            "slider" -> Widget.Slider(
                id = id, box = box, style = style, timing = timing, group = group,
                visible = visible, z = z,
                orientation = runCatching {
                    Widget.Slider.Orientation.valueOf(o.str("orientation") ?: "Horizontal")
                }.getOrDefault(Widget.Slider.Orientation.Horizontal),
                steps = o["steps"]?.jsonPrimitive?.int ?: 0,
                binding = o["binding"]?.jsonObject?.let(::decodeBinding) ?: Binding.Hold(emptyList()),
            )
            "itembar" -> Widget.ItemBar(
                id = id, box = box, style = style, timing = timing, group = group,
                visible = visible, z = z,
                slots = o["slots"]?.jsonPrimitive?.int ?: 9,
                keyBase = o["keyBase"]?.jsonPrimitive?.int ?: com.torch.launcher.input.GlfwKey.NUM_1,
            )
            else -> null
        }
    }

    private fun encodeBinding(b: Binding): JsonObject = buildJsonObject {
        when (b) {
            is Binding.Hold -> { put("kind", "hold"); put("keys", ints(b.keys)) }
            is Binding.Tap -> { put("kind", "tap"); put("keys", ints(b.keys)); put("hold", b.holdMillis) }
            is Binding.Rapid -> { put("kind", "rapid"); put("keys", ints(b.keys)); put("interval", b.intervalMillis) }
            is Binding.Toggle -> { put("kind", "toggle"); put("keys", ints(b.keys)) }
            is Binding.Text -> { put("kind", "text"); put("text", b.content) }
            is Binding.Command -> { put("kind", "command"); put("text", b.text) }
            is Binding.SwitchGroup -> { put("kind", "switchGroup"); put("group", b.groupId) }
            is Binding.Macro -> {
                put("kind", "macro")
                put("loop", b.loop)
                put("steps", buildJsonArray {
                    b.steps.forEach { s ->
                        add(buildJsonObject {
                            when (s) {
                                is Binding.Macro.Step.Press -> {
                                    put("s", "press"); put("keys", ints(s.keys)); put("hold", s.holdMillis)
                                }
                                is Binding.Macro.Step.Delay -> { put("s", "delay"); put("ms", s.millis) }
                                is Binding.Macro.Step.Look -> { put("s", "look"); put("dx", s.dx); put("dy", s.dy) }
                                is Binding.Macro.Step.Scroll -> { put("s", "scroll"); put("amount", s.amount) }
                                is Binding.Macro.Step.Type -> { put("s", "type"); put("text", s.text) }
                            }
                        })
                    }
                })
            }
            Binding.CursorMode -> put("kind", "cursorMode")
            Binding.Keyboard -> put("kind", "keyboard")
            Binding.Menu -> put("kind", "menu")
            Binding.Screenshot -> put("kind", "screenshot")
            Binding.HideOverlay -> put("kind", "hideOverlay")
        }
    }

    private fun decodeBinding(o: JsonObject): Binding = when (o.str("kind")) {
        "hold" -> Binding.Hold(o["keys"]?.let(::intsOf) ?: emptyList())
        "tap" -> Binding.Tap(
            o["keys"]?.let(::intsOf) ?: emptyList(),
            o["hold"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(40L) } ?: 40L,
        )
        "rapid" -> Binding.Rapid(
            o["keys"]?.let(::intsOf) ?: emptyList(),
            o["interval"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(100L) } ?: 100L,
        )
        "toggle" -> Binding.Toggle(o["keys"]?.let(::intsOf) ?: emptyList())
        "text" -> Binding.Text(o.str("text") ?: "")
        "command" -> Binding.Command(o.str("text") ?: "")
        "switchGroup" -> Binding.SwitchGroup(o.str("group") ?: Group.MAIN)
        "macro" -> Binding.Macro(
            o["steps"]?.jsonArray?.mapNotNull { el ->
                val s = el.jsonObject
                when (s.str("s")) {
                    "press" -> Binding.Macro.Step.Press(
                        s["keys"]?.let(::intsOf) ?: emptyList(),
                        s["hold"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(50L) } ?: 50L,
                    )
                    "delay" -> Binding.Macro.Step.Delay(
                        s["ms"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(0L) } ?: 0L,
                    )
                    "look" -> Binding.Macro.Step.Look(
                        s["dx"]?.jsonPrimitive?.float ?: 0f,
                        s["dy"]?.jsonPrimitive?.float ?: 0f,
                    )
                    "scroll" -> Binding.Macro.Step.Scroll(s["amount"]?.jsonPrimitive?.float ?: 0f)
                    "type" -> Binding.Macro.Step.Type(s.str("text") ?: "")
                    else -> null
                }
            } ?: emptyList(),
            o["loop"]?.jsonPrimitive?.boolean ?: false,
        )
        "cursorMode" -> Binding.CursorMode
        "keyboard" -> Binding.Keyboard
        "menu" -> Binding.Menu
        "screenshot" -> Binding.Screenshot
        "hideOverlay" -> Binding.HideOverlay
        else -> Binding.Hold(emptyList())
    }

    private fun encodeBox(b: Box) = buildJsonObject {
        put("x", encodeDim(b.x)); put("y", encodeDim(b.y))
        put("w", encodeDim(b.width)); put("h", encodeDim(b.height))
    }

    private fun encodeDim(d: Dim) = buildJsonObject {
        when (d) {
            is Dim.Percent -> { put("u", "pct"); put("v", d.value) }
            is Dim.Screen -> { put("u", "scr"); put("v", d.value) }
            is Dim.Dp -> { put("u", "dp"); put("v", d.value) }
            Dim.Zero -> { put("u", "zero"); put("v", 0f) }
        }
    }

    private fun decodeBox(o: JsonObject) = Box(
        x = o["x"]?.jsonObject?.let(::decodeDim) ?: Dim.Zero,
        y = o["y"]?.jsonObject?.let(::decodeDim) ?: Dim.Zero,
        width = o["w"]?.jsonObject?.let(::decodeDim) ?: Dim.Screen(0.12f),
        height = o["h"]?.jsonObject?.let(::decodeDim) ?: Dim.Screen(0.12f),
    )

    private fun decodeDim(o: JsonObject): Dim {
        val v = o["v"]?.jsonPrimitive?.float ?: 0f
        return when (o.str("u")) {
            "pct" -> Dim.Percent(v)
            "scr" -> Dim.Screen(v)
            "dp" -> Dim.Dp(v)
            else -> Dim.Zero
        }
    }

    private fun encodeStyle(s: Style) = buildJsonObject {
        put("fill", s.fill); put("pressed", s.pressedFill)
        put("stroke", s.stroke); put("strokeW", s.strokeWidthDp)
        put("r", s.corners.topLeft); put("alpha", s.alpha)
        put("textColor", s.textColor); put("textSize", s.textSizeDp)
        put("glow", s.glowOnPress)
    }

    private fun decodeStyle(o: JsonObject) = Style(
        fill = o["fill"]?.jsonPrimitive?.int ?: 0x33FFFFFF.toInt(),
        pressedFill = o["pressed"]?.jsonPrimitive?.int ?: 0x66FFFFFF.toInt(),
        stroke = o["stroke"]?.jsonPrimitive?.int ?: 0x88FFFFFF.toInt(),
        strokeWidthDp = o["strokeW"]?.jsonPrimitive?.float ?: 1.5f,
        corners = Corners.all(o["r"]?.jsonPrimitive?.float ?: 10f),
        alpha = o["alpha"]?.jsonPrimitive?.float ?: 1f,
        textColor = o["textColor"]?.jsonPrimitive?.int ?: 0xFFFFFFFF.toInt(),
        textSizeDp = o["textSize"]?.jsonPrimitive?.float ?: 12f,
        glowOnPress = o["glow"]?.jsonPrimitive?.boolean ?: true,
    )

    private fun encodeTiming(t: Timing) = buildJsonObject {
        put("long", t.longPressMillis); put("double", t.doubleTapMillis); put("slop", t.tapSlopDp)
    }

    private fun decodeTiming(o: JsonObject) = Timing(
        longPressMillis = o["long"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(400L) } ?: 400L,
        doubleTapMillis = o["double"]?.jsonPrimitive?.let { runCatching { it.content.toLong() }.getOrDefault(260L) } ?: 260L,
        tapSlopDp = o["slop"]?.jsonPrimitive?.float ?: 12f,
    )

    private fun ints(list: List<Int>): JsonArray = buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }

    private fun intsOf(el: JsonElement): List<Int> =
        runCatching { el.jsonArray.map { it.jsonPrimitive.int } }.getOrDefault(emptyList())

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()
}
