package com.github.umer0586.droidpad.connectiontests

import com.github.umer0586.droidpad.data.SliderEvent
import com.github.umer0586.droidpad.data.SwitchEvent
import com.github.umer0586.droidpad.data.connection.MqttConnection
import com.github.umer0586.droidpad.data.connectionconfig.MqttConfig
import com.github.umer0586.droidpad.data.connectionconfig.MqttMapping
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter
import com.github.umer0586.droidpad.data.database.entities.ConnectionType
import com.github.umer0586.droidpad.data.database.entities.ItemType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MqttTxLimitTest {
    private val config = MqttConfig(mapping = MqttMapping(enabled = true, entries = listOf(
        MqttParameter("slider", publish = "out", limitTxTo1Hz = true),
        MqttParameter("switch", publish = "out", limitTxTo1Hz = true),
        MqttParameter("fast", publish = "out")
    )))

    private class Recorder(scope: TestScope, config: MqttConfig) : MqttConnection(
        config, StandardTestDispatcher(scope.testScheduler), scope,
        mapOf("slider" to ItemType.SLIDER, "switch" to ItemType.SWITCH, "fast" to ItemType.SLIDER)
    ) {
        val sent = mutableListOf<String>()
        override val connectionType = ConnectionType.MQTT_V3
        override suspend fun setup() = onConnected()
        override fun subscribe(topic: String, qos: Int) {}
        override fun publish(topic: String, payload: ByteArray) { sent.add(payload.decodeToString()) }
        override fun closeClient() {}
        fun loseConnection() = onDisconnected()
    }

    @Test
    fun sendsFirstThenLatestOncePerSecondPerRow() = runTest {
        val client = Recorder(this, MqttConfig.fromJson(config.toJson()))
        client.setup()
        client.sendData(SliderEvent("slider", value = 1f).toJson())
        client.sendData(SliderEvent("slider", value = 2f).toJson())
        client.sendData(SwitchEvent("switch", state = true).toJson())
        client.sendData(SwitchEvent("switch", state = false).toJson())
        runCurrent()
        assertEquals(listOf("1.0", "ON"), client.sent)
        advanceTimeBy(999)
        client.sendData(SliderEvent("slider", value = 3f).toJson())
        runCurrent()
        assertEquals(2, client.sent.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("1.0", "ON", "3.0", "OFF"), client.sent)
        client.sendData(SliderEvent("slider", value = 4f).toJson())
        advanceTimeBy(2001)
        assertEquals(listOf("1.0", "ON", "3.0", "OFF", "4.0"), client.sent)
    }

    @Test
    fun unlimitedAndJsonMessagesPassThroughImmediately() = runTest {
        val client = Recorder(this, config)
        client.setup()
        val json = Recorder(this, config.copy(mapping = config.mapping.copy(enabled = false)))
        json.setup()
        repeat(3) {
            client.sendData(SliderEvent("fast", value = it.toFloat()).toJson())
            json.sendData(SliderEvent("slider", value = it.toFloat()).toJson())
        }
        assertEquals(listOf("0.0", "1.0", "2.0"), client.sent)
        assertEquals(3, json.sent.size)
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun pendingCommandsNeverCarryAcrossConnections() = runTest {
        val client = Recorder(this, config)
        repeat(2) { index ->
            client.setup()
            client.sendData(SliderEvent("slider", value = 1f).toJson())
            runCurrent()
            client.sendData(SliderEvent("slider", value = 2f).toJson())
            if (index == 0) client.loseConnection() else client.tearDown()
        }
        advanceTimeBy(2000)
        assertEquals(listOf("1.0", "1.0"), client.sent)
    }
}
