/*
 *     This file is a part of DroidPad (https://www.github.com/UmerCodez/DroidPad)
 *     Copyright (C) 2025 Umer Farooq (umerfarooq2383@gmail.com)
 *
 *     DroidPad is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     DroidPad is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with DroidPad. If not, see <https://www.gnu.org/licenses/>.
 *
 */

package com.github.umer0586.droidpad.data.connectionconfig

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json


@Serializable
data class MqttConfig(
    val brokerIp: String = "127.0.0.1",
    val brokerPort: Int = 1883,
    val qos: Int = 2,
    @SerialName("topic") val txTopic: String = DEFAULT_TX_TOPIC,
    val connectionTimeoutSecs: Int = 5,
    val clientId: String = "DroidPad",
    val useCredentials: Boolean = false,
    val userName: String = "",
    val password: String = "",
    val useSSL: Boolean = false,
    val useWebsocket: Boolean = false,
    val mapping: MqttMapping = MqttMapping(),
    val rxTopic: String = DEFAULT_RX_TOPIC
){

    fun toJson() = Json.encodeToString(this)

    companion object {
        const val DEFAULT_TX_TOPIC = "DroidPad/Events"
        const val DEFAULT_RX_TOPIC = "DroidPad/feed"

        fun fromJson(json: String) = Json.decodeFromString<MqttConfig>(json)
    }

    val brokerAddress get() = "$brokerIp:$brokerPort"

    val brokerUri: String
        get() {
            val scheme = when {
                useWebsocket && useSSL -> "wss"
                useWebsocket -> "ws"
                useSSL -> "ssl"
                else -> "tcp"
            }
            return "$scheme://$brokerAddress"
        }

    // Avoid stale subscriptions when using custom topics.
    val cleanSession get() = mapping.enabled || rxTopic != DEFAULT_RX_TOPIC
}

internal object MqttTopics {
    fun isExact(topic: String): Boolean =
        topic.isNotBlank() && topic.none { it in "#+\u0000" } && topic.encodeToByteArray().size <= 65535

    // Keep the original JSON transmit field's whitespace rule.
    fun isValidTx(topic: String): Boolean = topic.isNotEmpty() && topic.none { it.isWhitespace() }
}
