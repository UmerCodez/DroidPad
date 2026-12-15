package com.github.umer0586.droidpad.data.connectionconfig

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
        val path = topic(name)
        return name.isNotBlank() && path.none { it in "#+\u0000" } &&
            path.encodeToByteArray().size <= 65535
    }
}

@Serializable
data class MqttParameter(
    val id: String,
    val type: ItemType,
    val subscribe: String = "",
    val publish: String = "",
    val on: String = "ON",
    val off: String = "OFF"
) {
    val binary get() = type == ItemType.LED || type == ItemType.SWITCH
    val canPublish get() = type == ItemType.SLIDER || type == ItemType.SWITCH

    internal fun isValid(): Boolean {
        if (id.isBlank() || type !in supportedTypes) return false
        if (subscribe.isEmpty() && publish.isEmpty()) return false
        if (!canPublish && publish.isNotEmpty()) return false
        return !binary || (on.isNotEmpty() && off.isNotEmpty() && on != off)
    }

    companion object {
        val supportedTypes = setOf(ItemType.GAUGE, ItemType.LED, ItemType.SLIDER, ItemType.SWITCH)
    }
}
