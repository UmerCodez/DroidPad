package com.github.umer0586.droidpad.data.connection

import com.github.umer0586.droidpad.data.connectionconfig.MqttConfig
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter
import com.github.umer0586.droidpad.data.database.entities.ItemType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.put

internal data class MqttPublication(
    val topic: String,
    val payload: String,
    val limitedRowId: String? = null
)

/** Translate at the MQTT boundary so the play screen always sees DroidPad events. */
internal class MqttRouter(
    private val config: MqttConfig,
    private val widgets: Map<String, ItemType> = emptyMap()
) {
    private val mapping = config.mapping
    private val entries = if (mapping.enabled && mapping.isValid()) {
        mapping.entries.filter { widgets[it.id] in MqttParameter.supportedTypes }
    } else emptyList()
    private val inputs = entries.filter { it.subscribe.isNotEmpty() }.groupBy { mapping.topic(it.subscribe) }
    private val outputs = entries.filter { it.publish.isNotEmpty() }.associateBy { it.id }

    val subscriptions = if (mapping.enabled) inputs.keys else setOf(config.rxTopic)

    fun incoming(topic: String, payload: String): List<String> {
        if (!mapping.enabled) return if (topic in subscriptions) listOf(payload) else emptyList()
        return inputs[topic].orEmpty().mapNotNull { it.event(payload) }
    }

    private fun MqttParameter.event(payload: String): String? {
        val type = widgets.getValue(id)
        val binary = type == ItemType.LED || type == ItemType.SWITCH
        val value = if (binary) {
            val active = when (payload) {
                on -> true
                off -> false
                else -> return null
            }
            if (type == ItemType.SWITCH) JsonPrimitive(active) else JsonPrimitive(if (active) "ON" else "OFF")
        } else {
            JsonPrimitive(payload.toFloatOrNull()?.takeIf { it.isFinite() } ?: return null)
        }
        return buildJsonObject {
            put("id", id)
            put("type", type.name)
            put(if (binary) "state" else "value", value)
        }.toString()
    }

    fun outgoing(data: String): MqttPublication? {
        if (!mapping.enabled) return MqttPublication(config.txTopic, data)
        val event = try {
            Json.parseToJsonElement(data) as? JsonObject ?: return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val id = event["id"] as? JsonPrimitive ?: return null
        val entry = outputs[id.content] ?: return null
        val type = widgets.getValue(entry.id)
        if (!id.isString || event["type"] != JsonPrimitive(type.name)) return null
        val payload = when (type) {
            ItemType.SLIDER -> (event["value"] as? JsonPrimitive)?.floatOrNull
                ?.takeIf { it.isFinite() }?.toString() ?: return null
            ItemType.SWITCH -> when ((event["state"] as? JsonPrimitive)?.booleanOrNull) {
                true -> entry.on
                false -> entry.off
                null -> return null
            }
            else -> return null
        }
        return MqttPublication(mapping.topic(entry.publish), payload, entry.id.takeIf { entry.limitTxTo1Hz })
    }
}
