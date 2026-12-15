package com.github.umer0586.droidpad.data.connectionconfig

import com.github.umer0586.droidpad.data.database.entities.ControlPadItem
import com.github.umer0586.droidpad.data.database.entities.ItemType
import kotlinx.serialization.Serializable

@Serializable
data class MqttMapping(
    val enabled: Boolean = false,
    val prefix: String = "",
    val entries: List<MqttParameter> = emptyList()
) {
    fun topic(name: String): String =
        if (prefix.isEmpty()) name else prefix.trimEnd('/') + "/" + name.trimStart('/')

    fun isValid(): Boolean {
        if (entries.isEmpty() || entries.distinctBy { it.id }.size != entries.size) return false
        return entries.all { it.isValid() && validTopic(it.subscribe) && validTopic(it.publish) }
    }

    private fun validTopic(name: String): Boolean {
        if (name.isEmpty()) return true // This direction is disabled.
        return name.isNotBlank() && MqttTopics.isExact(topic(name))
    }
}

@Serializable
data class MqttParameter(
    val id: String,
    val subscribe: String = "",
    val publish: String = "",
    val on: String = "ON",
    val off: String = "OFF",
    val limitTxTo1Hz: Boolean = false
) {
    internal fun isValid(): Boolean =
        id.isNotBlank() && (subscribe.isNotEmpty() || publish.isNotEmpty()) &&
            on.isNotEmpty() && off.isNotEmpty() && on != off

    companion object {
        val supportedTypes = setOf(ItemType.GAUGE, ItemType.LED, ItemType.SLIDER, ItemType.SWITCH)
    }
}

// A label can share an identifier with a gauge. Filter before indexing by ID.
internal fun List<ControlPadItem>.mqttWidgets(): Map<String, ItemType> =
    filter { it.itemType in MqttParameter.supportedTypes }
        .associate { it.itemIdentifier to it.itemType }
