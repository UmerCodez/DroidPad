package com.github.umer0586.droidpad.connectiontests

import app.cash.turbine.test
import com.github.umer0586.droidpad.data.GaugeEvent
import com.github.umer0586.droidpad.data.LedEvent
import com.github.umer0586.droidpad.data.SliderEvent
import com.github.umer0586.droidpad.data.SwitchEvent
import com.github.umer0586.droidpad.data.connection.MqttPublication
import com.github.umer0586.droidpad.data.connection.MqttRouter
import com.github.umer0586.droidpad.data.connection.Mqttv3Connection
import com.github.umer0586.droidpad.data.connection.Mqttv5Connection
import com.github.umer0586.droidpad.data.connectionconfig.MqttConfig
import com.github.umer0586.droidpad.data.connectionconfig.MqttMapping
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter
import com.github.umer0586.droidpad.data.connectionconfig.mqttWidgets
import com.github.umer0586.droidpad.data.database.entities.ControlPadItem
import com.github.umer0586.droidpad.data.database.entities.ItemType
import com.github.umer0586.droidpad.ui.components.LEDSTATE
import kotlinx.coroutines.test.runTest
import org.eclipse.paho.client.mqttv3.MqttMessage as V3Message
import org.eclipse.paho.mqttv5.common.MqttMessage as V5Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MqttRouterTest {
    private val gauge = MqttParameter("temp", subscribe = "temperature")
    private val slider = MqttParameter("target", "target", "target/set")
    private val led = MqttParameter("avail", "status", on = "online", off = "offline")
    private val toggle = MqttParameter("power", "state", "set", "1", "0")
    private val mapping = MqttMapping(true, "room/", listOf(gauge, slider, led, toggle))
    private val config = MqttConfig(mapping = mapping)
    private val widgets = mapOf(
        "temp" to ItemType.GAUGE, "target" to ItemType.SLIDER,
        "avail" to ItemType.LED, "power" to ItemType.SWITCH
    )
    private val router = MqttRouter(config, widgets)

    @Test
    fun oldConfigurationPreservesJsonAndTopics() {
        val old = MqttConfig.fromJson("""{"topic":"commands"}""")
        assertFalse(old.mapping.enabled)
        assertEquals("""{"topic":"commands"}""", old.toJson())
        val legacy = MqttRouter(old)
        val data = """{"type":"BUTTON","id":"button","state":"CLICK"}"""
        assertEquals(setOf("DroidPad/feed"), legacy.subscriptions)
        assertEquals(listOf(data), legacy.incoming("DroidPad/feed", data))
        assertEquals(MqttPublication("commands", data), legacy.outgoing(data))
    }

    @Test
    fun customReceiveTopicIsIndependentOfTransmitAndManualMappings() {
        val settings = MqttConfig(txTopic = "commands", rxTopic = "room/feed")
        val json = MqttRouter(MqttConfig.fromJson(settings.toJson()))
        assertEquals(setOf("room/feed"), json.subscriptions)
        assertEquals(listOf("{}"), json.incoming("room/feed", "{}"))
        assertTrue(json.incoming("DroidPad/feed", "{}").isEmpty())
        assertEquals(MqttPublication("commands", "{}"), json.outgoing("{}"))
        val mapped = MqttRouter(settings.copy(mapping = mapping), widgets)
        assertEquals(router.subscriptions, mapped.subscriptions)
        assertTrue(mapped.incoming("room/feed", "{}").isEmpty())
    }

    @Test
    fun settingsRoundTripAndSubscriptionsAreExact() {
        assertEquals(config, MqttConfig.fromJson(config.toJson()))
        assertEquals(setOf("room/temperature", "room/target", "room/status", "room/state"), router.subscriptions)
        assertTrue(router.incoming("room/target/set", "23").isEmpty())
        assertTrue(router.incoming("DroidPad/feed", "{}").isEmpty())
    }

    @Test
    fun labelWithSameIdCannotHideGaugeSubscription() {
        val item = ControlPadItem(itemIdentifier = "temp", controlPadId = 1, itemType = ItemType.GAUGE)
        val label = item.copy(itemType = ItemType.LABEL)
        for (items in listOf(listOf(item, label), listOf(label, item))) {
            val mapped = MqttRouter(config, items.mqttWidgets())
            assertEquals(setOf("room/temperature"), mapped.subscriptions)
        }
    }

    @Test
    fun numericValuesUseExistingWidgetEvents() {
        val reading = router.incoming("room/temperature", "17.6").single()
        assertEquals(GaugeEvent("temp", value = 17.6f), GaugeEvent.fromJson(reading))
        val target = SliderEvent("target", value = 22.5f)
        assertEquals(target, SliderEvent.fromJson(router.incoming("room/target", "22.5").single()))
        assertEquals(MqttPublication("room/target/set", "22.5"), router.outgoing(target.toJson()))
    }

    @Test
    fun binaryValuesAreMappedExactly() {
        assertEquals(LEDSTATE.ON, LedEvent.fromJson(router.incoming("room/status", "online").single()).state)
        assertEquals(LEDSTATE.OFF, LedEvent.fromJson(router.incoming("room/status", "offline").single()).state)
        assertTrue(router.incoming("room/status", "unknown").isEmpty())
        assertFalse(SwitchEvent.fromJson(router.incoming("room/state", "0").single()).state)
        assertEquals(MqttPublication("room/set", "1"), router.outgoing(SwitchEvent("power", state = true).toJson()))
    }

    @Test
    fun ignoresMalformedAndUnmappedEvents() {
        listOf("", "NaN", "Infinity", "invalid").forEach {
            assertTrue(router.incoming("room/temperature", it).isEmpty())
        }
        assertNull(router.outgoing("invalid"))
        assertNull(router.outgoing(SwitchEvent("target", state = true).toJson()))
        assertNull(router.outgoing(SliderEvent("other", value = 23f).toJson()))
    }

    @Test
    fun oneWayMappingsDoNotFallBackToJson() {
        val input = slider.copy(publish = "")
        val output = toggle.copy(subscribe = "")
        val oneWay = MqttRouter(config.copy(mapping = MqttMapping(true, entries = listOf(input, output))), widgets)
        assertEquals(setOf("target"), oneWay.subscriptions)
        assertNull(oneWay.outgoing(SliderEvent("target", value = 22f).toJson()))
        assertEquals(MqttPublication("set", "0"), oneWay.outgoing(SwitchEvent("power", state = false).toJson()))
    }

    @Test
    fun bothClientsDeliverMappedReadings() = runTest {
        val v3 = Mqttv3Connection(config, scope = this, widgets = widgets)
        val v5 = Mqttv5Connection(config, scope = this, widgets = widgets)
        val expected = GaugeEvent("temp", value = 20f)
        v3.receivedData.test {
            v3.messageArrived("room/temperature", V3Message("20".toByteArray()))
            assertEquals(expected, GaugeEvent.fromJson(awaitItem()))
        }
        v5.receivedData.test {
            v5.messageArrived("room/temperature", V5Message("20".toByteArray()))
            assertEquals(expected, GaugeEvent.fromJson(awaitItem()))
        }
    }

    @Test
    fun rejectsAmbiguousOrInvalidMappings() {
        assertFalse(mapping.copy(entries = listOf(gauge, gauge)).isValid())
        assertFalse(mapping.copy(prefix = "room/+").isValid())
        assertFalse(mapping.copy(entries = listOf(led.copy(off = led.on))).isValid())
        assertFalse(mapping.copy(entries = listOf(gauge.copy(subscribe = ""))).isValid())
    }
}
