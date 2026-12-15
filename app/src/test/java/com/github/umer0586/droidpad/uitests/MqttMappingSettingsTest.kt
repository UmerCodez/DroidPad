package com.github.umer0586.droidpad.uitests

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.github.umer0586.droidpad.data.connectionconfig.MqttMapping
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter
import com.github.umer0586.droidpad.data.database.entities.ItemType
import com.github.umer0586.droidpad.ui.screens.connectionconfigscreen.ConnectionConfigScreenEvent
import com.github.umer0586.droidpad.ui.screens.connectionconfigscreen.ConnectionConfigScreenState
import com.github.umer0586.droidpad.ui.screens.connectionconfigscreen.MqttMappingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MqttMappingSettingsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun receiveTopicAppearsAboveTransmitOnlyInJsonMode() {
        var state by mutableStateOf(ConnectionConfigScreenState())
        compose.setContent {
            Column {
                MqttMappingSettings(state) { event ->
                    when (event) {
                        is ConnectionConfigScreenEvent.OnRxTopicChange -> state = state.copy(rxTopic = event.topic)
                        is ConnectionConfigScreenEvent.OnMappingChange -> state = state.copy(mapping = event.mapping)
                        else -> error("Unexpected event")
                    }
                }
            }
        }
        val rx = compose.onNodeWithText("RX Topic")
        val tx = compose.onNodeWithText("TX Topic")
        assertTrue(rx.fetchSemanticsNode().boundsInRoot.bottom <= tx.fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("DroidPad/feed").assertExists()
        val guide = compose.onNodeWithText("Sending JSON Messages to DroidPad")
        guide.assertExists()
        rx.performTextReplacement("room/feed")
        compose.onNode(isToggleable()).performClick()
        rx.assertDoesNotExist()
        tx.assertDoesNotExist()
        guide.assertDoesNotExist()
        compose.onNodeWithText("plain-text UTF-8", substring = true).assertExists()
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText("room/feed").assertExists()
    }

    @Test
    fun editVariableByHandOrFromWidgetList() {
        val slider = MqttParameter("target")
        var state by mutableStateOf(ConnectionConfigScreenState(
            mapping = MqttMapping(enabled = true), widgets = mapOf(slider.id to ItemType.SLIDER)
        ))
        compose.setContent {
            Column {
                MqttMappingSettings(state) { event ->
                    if (event is ConnectionConfigScreenEvent.OnMappingChange) {
                        state = state.copy(mapping = event.mapping)
                    }
                }
            }
        }
        compose.onNodeWithText("Add row").performClick()
        compose.onNodeWithText("Subscribe").performTextReplacement("room/setpoint")
        val variable = compose.onNodeWithContentDescription("DroidPad variable")
        variable.performTextReplacement("future")
        compose.runOnIdle {
            assertFalse(state.hasMqttTopicError)
            assertEquals("future", state.mapping.entries.single().id)
        }
        compose.onNodeWithContentDescription("Choose widget ID").performClick()
        compose.onNodeWithText("target").performClick()
        val settings = compose.onNodeWithContentDescription("Mapping settings target")
        val publish = compose.onNodeWithText("Publish topic (optional)")
        publish.assertDoesNotExist()
        settings.performClick()
        publish.performTextReplacement("room/setpoint/set")
        compose.onNodeWithContentDescription("Limit TX to 1 Hz").performClick()
        settings.performClick()
        publish.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(slider.copy(subscribe = "room/setpoint", publish = "room/setpoint/set", limitTxTo1Hz = true),
                state.mapping.entries.single())
        }
        settings.performClick()
        compose.onNodeWithText("room/setpoint/set").assertExists()
        compose.onNodeWithText("Delete mapping").performClick()
        compose.runOnIdle { assertTrue(state.mapping.entries.isEmpty()) }
    }
}
