package com.github.umer0586.droidpad.ui.screens.connectionconfigscreen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.umer0586.droidpad.data.connectionconfig.MqttMapping
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter

@Composable
internal fun MqttMappingSettings(
    state: ConnectionConfigScreenState,
    onEvent: (ConnectionConfigScreenEvent) -> Unit
) {
    val mapping = state.mapping
    fun update(value: MqttMapping) = onEvent(ConnectionConfigScreenEvent.OnMappingChange(value))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Map topics to widgets", Modifier.padding(end = 12.dp))
        Switch(checked = mapping.enabled, onCheckedChange = { update(mapping.copy(enabled = it)) })
    }
    if (!mapping.enabled) {
        OutlinedTextField(
            value = state.topic,
            singleLine = true,
            onValueChange = { onEvent(ConnectionConfigScreenEvent.OnTopicChange(it)) },
            shape = RoundedCornerShape(50),
            label = { Text("Topic") },
            isError = state.hasMqttTopicError
        )
        return
    }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Text("Only mapped widgets send or receive data. Use exact topics without + or #.")
        MappingField("Topic prefix (optional)", mapping.prefix) { update(mapping.copy(prefix = it)) }
        mapping.entries.forEachIndexed { index, entry ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${entry.id} (${entry.type})", Modifier.weight(1f))
                TextButton(onClick = {
                    update(mapping.copy(entries = mapping.entries.filterIndexed { i, _ -> i != index }))
                }) { Text("Remove") }
            }
            if (state.widgets.none { it.id == entry.id && it.type == entry.type }) {
                Text("Widget missing. Remove this mapping.", color = MaterialTheme.colorScheme.error)
            }
            ParameterFields(entry) { changed ->
                update(mapping.copy(entries = mapping.entries.toMutableList().apply { set(index, changed) }))
            }
        }
        val available = state.widgets.filter { widget -> mapping.entries.none { it.id == widget.id } }
        Box {
            var expanded by remember { mutableStateOf(false) }
            TextButton(enabled = available.isNotEmpty(), onClick = { expanded = true }) {
                Text("Add mapping")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                available.forEach { widget ->
                    DropdownMenuItem(
                        text = { Text("${widget.id} (${widget.type})") },
                        onClick = {
                            expanded = false
                            update(mapping.copy(entries = mapping.entries + widget))
                        }
                    )
                }
            }
        }
        if (mapping.entries.isEmpty()) {
            Text("Add a gauge, LED, slider or switch to the pad and select it here.")
        } else if (!mapping.isValid()) {
            Text("Enter at least one valid topic per widget and distinct, nonempty on/off values.",
                color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ParameterFields(entry: MqttParameter, update: (MqttParameter) -> Unit) {
    MappingField("Subscribe topic", entry.subscribe) { update(entry.copy(subscribe = it)) }
    if (entry.canPublish) {
        MappingField("Publish topic", entry.publish) { update(entry.copy(publish = it)) }
    }
    if (entry.binary) {
        MappingField("On value", entry.on) { update(entry.copy(on = it)) }
        MappingField("Off value", entry.off) { update(entry.copy(off = it)) }
    }
}

@Composable
private fun MappingField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, singleLine = true, label = { Text(label) })
}
