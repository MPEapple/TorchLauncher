package com.torch.launcher.core.version

import com.torch.launcher.core.CoreMessages
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Mojang 的启动参数在 JSON 里有两种形态：直接是字符串，或带 rules 的对象。
 * 数据类装不下这种联合类型，所以自定义序列化器把两种形态归一到 ArgumentNode。
 */
object ArgumentNodeSerializer : KSerializer<ArgumentNode> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ArgumentNode")

    override fun deserialize(decoder: Decoder): ArgumentNode {
        val input = decoder as? JsonDecoder ?: error(CoreMessages.ARGUMENT_JSON_ONLY)
        return when (val el = input.decodeJsonElement()) {
            is JsonPrimitive -> ArgumentNode.Plain(el.content)
            is JsonObject -> {
                val rules = el["rules"]?.let { input.json.decodeFromJsonElement<List<Rule>>(it) }
                    ?: emptyList()
                val raw = el["value"] ?: error(CoreMessages.ARGUMENT_VALUE_MISSING)
                val values = when (raw) {
                    is JsonArray -> raw.map { it.jsonPrimitive.content }
                    is JsonPrimitive -> listOf(raw.content)
                    else -> error(CoreMessages.ARGUMENT_VALUE_UNSUPPORTED)
                }
                ArgumentNode.Conditional(rules, values)
            }
            else -> error(CoreMessages.ARGUMENT_NODE_UNSUPPORTED)
        }
    }

    override fun serialize(encoder: Encoder, value: ArgumentNode) {
        val out = encoder as? JsonEncoder ?: error(CoreMessages.ARGUMENT_JSON_ONLY)
        when (value) {
            is ArgumentNode.Plain -> out.encodeJsonElement(JsonPrimitive(value.raw))
            is ArgumentNode.Conditional -> out.encodeJsonElement(
                buildJsonObject {
                    put("rules", out.json.encodeToJsonElement(value.rules))
                    put("value", JsonArray(value.values.map { JsonPrimitive(it) }))
                }
            )
        }
    }
}
