package com.github.umer0586.droidpad.ui.screens.connectionconfigscreen

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.umer0586.droidpad.data.connectionconfig.MqttMapping
import com.github.umer0586.droidpad.data.connectionconfig.MqttParameter
import com.github.umer0586.droidpad.data.database.entities.ItemType

private const val JSON_GUIDE = "https://github.com/UmerCodez/DroidPad/blob/main/README.md" +
    "#user-content-sending-json-messages-to-droidpad"

@Composable
internal fun MqttMappingSettings(
    state: ConnectionConfigScreenState,
    onEvent: (ConnectionConfigScreenEvent) -> Unit
) {
    val mapping = state.mapping
    fun update(value: MqttMapping) = onEvent(ConnectionConfigScreenEvent.OnMappingChange(value))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Manually specify topics", Modifier.padding(end = 12.dp))
        Switch(checked = mapping.enabled, onCheckedChange = { update(mapping.copy(enabled = it)) })
    }
    if (!mapping.enabled) {
        OutlinedTextField(
            value = state.rxTopic,
            singleLine = true,
            onValueChange = { onEvent(ConnectionConfigScreenEvent.OnRxTopicChange(it)) },
            shape = RoundedCornerShape(50),
            label = { Text("RX Topic") },
            isError = state.hasRxTopicError
        )
        OutlinedTextField(
            value = state.txTopic,
            singleLine = true,
            onValueChange = { onEvent(ConnectionConfigScreenEvent.OnTxTopicChange(it)) },
            shape = RoundedCornerShape(50),
            label = { Text("TX Topic") },
            isError = state.hasTxTopicError
        )
        val uriHandler = LocalUriHandler.current
        val context = LocalContext.current
        TextButton(onClick = {
            try {
                uriHandler.openUri(JSON_GUIDE)
            } catch (_: IllegalArgumentException) {
                Toast.makeText(context, "Could not open the JSON guide", Toast.LENGTH_SHORT).show()
            }
        }) {
            Text("Sending JSON Messages to DroidPad")
        }
        return
    }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Each message carries one plain-text UTF-8 value, such as 21.5 or ON.",
            style = MaterialTheme.typography.bodySmall
        )
        MappingField("Topic prefix (optional)", mapping.prefix) { update(mapping.copy(prefix = it)) }
        Row(Modifier.padding(end = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MQTT topic", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("DroidPad variable", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        }
        mapping.entries.forEachIndexed { index, entry ->
            HorizontalDivider()
            val duplicate = mapping.entries.count { it.id == entry.id } > 1
            MappingRow(
                entry = entry,
                widgets = state.widgets,
                duplicate = duplicate,
                change = { changed ->
                    update(mapping.copy(entries = mapping.entries.toMutableList().apply { set(index, changed) }))
                },
                remove = {
                    update(mapping.copy(entries = mapping.entries.toMutableList().apply { removeAt(index) }))
                }
            )
        }
        HorizontalDivider()
        TextButton(onClick = {
            update(mapping.copy(entries = mapping.entries + MqttParameter("")))
        }) { Text("Add row") }
        if (mapping.entries.isNotEmpty() && !mapping.isValid()) {
            Text("Use unique IDs, exact topics without + or #, and distinct on/off values.",
                color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun MappingRow(
    entry: MqttParameter,
    widgets: Map<String, ItemType>,
    duplicate: Boolean,
    change: (MqttParameter) -> Unit,
    remove: () -> Unit
) {
    var expanded by remember(entry.id) { mutableStateOf(false) }
    val type = widgets[entry.id]
    val canPublish = type == ItemType.SLIDER || type == ItemType.SWITCH
    Row(Modifier.height(IntrinsicSize.Min)) {
        MappingField("Subscribe", entry.subscribe, Modifier.weight(1f).padding(end = 4.dp).fillMaxHeight()) {
            change(entry.copy(subscribe = it))
        }
        Box(Modifier.weight(1f).padding(start = 4.dp)) {
            VariableField(entry, widgets, duplicate, change)
        }
        IconButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = "Mapping settings ${entry.id}",
                tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
    if (expanded) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canPublish || type == null || entry.publish.isNotEmpty()) {
                MappingField("Publish topic (optional)", entry.publish) { change(entry.copy(publish = it)) }
            }
            if (canPublish || type == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Limit TX to 1 Hz", Modifier.weight(1f))
                    Switch(
                        checked = entry.limitTxTo1Hz,
                        onCheckedChange = { change(entry.copy(limitTxTo1Hz = it)) },
                        modifier = Modifier.semantics { contentDescription = "Limit TX to 1 Hz" }
                    )
                }
            }
            if (type != null && !canPublish) {
                Text("This widget only receives messages.", style = MaterialTheme.typography.bodySmall)
            }
            if (type == ItemType.LED || type == ItemType.SWITCH) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MappingField("On value", entry.on, Modifier.weight(1f)) { change(entry.copy(on = it)) }
                    MappingField("Off value", entry.off, Modifier.weight(1f)) { change(entry.copy(off = it)) }
                }
            }
            TextButton(onClick = {
                expanded = false
                remove()
            }) {
                Text("Delete mapping", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun VariableField(
    entry: MqttParameter,
    widgets: Map<String, ItemType>,
    duplicate: Boolean,
    change: (MqttParameter) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().semantics { contentDescription = "DroidPad variable" },
            value = entry.id,
            shape = RoundedCornerShape(50),
            label = { Text("Widget ID", maxLines = 1) },
            onValueChange = { id -> change(entry.copy(id = id)) },
            singleLine = true,
            isError = duplicate && entry.id.isNotEmpty(),
            trailingIcon = if (widgets.isEmpty()) null else ({
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose widget ID")
                }
            })
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            widgets.keys.forEach { id ->
                DropdownMenuItem(
                    text = { Text(id) },
                    onClick = {
                        expanded = false
                        change(entry.copy(id = id))
                    }
                )
            }
        }
    }
}

@Composable
private fun MappingField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        shape = RoundedCornerShape(50),
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) }
    )
}
