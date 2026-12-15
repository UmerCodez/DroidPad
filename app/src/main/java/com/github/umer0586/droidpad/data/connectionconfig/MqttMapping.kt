package com.github.umer0586.droidpad.data.connectionconfig

import com.github.umer0586.droidpad.data.database.entities.ItemType
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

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
        val path = topic(name)
        return name.isNotBlank() && path.none { it in "#+\u0000" } &&
            path.encodeToByteArray().size <= 65535
    }
}

// Older mappings included a widget type. The current pad is authoritative.
@OptIn(ExperimentalSerializationApi::class)
@JsonIgnoreUnknownKeys
@Serializable
data class MqttParameter(
    val id: String,
    val subscribe: String = "",
    val publish: String = "",
    val on: String = "ON",
    val off: String = "OFF"
) {
    internal fun isValid(): Boolean =
        id.isNotBlank() && (subscribe.isNotEmpty() || publish.isNotEmpty()) &&
            on.isNotEmpty() && off.isNotEmpty() && on != off

    companion object {
        val supportedTypes = setOf(ItemType.GAUGE, ItemType.LED, ItemType.SLIDER, ItemType.SWITCH)
    }
}
