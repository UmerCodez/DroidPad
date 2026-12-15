package com.github.umer0586.droidpad.data.connection

import com.github.umer0586.droidpad.data.connectionconfig.MqttConfig
import com.github.umer0586.droidpad.data.database.entities.ItemType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eclipse.paho.client.mqttv3.MqttException as MqttV3Exception
import org.eclipse.paho.mqttv5.common.MqttException as MqttV5Exception

abstract class MqttConnection(
    val mqttConfig: MqttConfig,
    val ioDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
    widgets: Map<String, ItemType>
) : Connection() {
    private val router = MqttRouter(mqttConfig, widgets)

    private class TxWindow {
        var latest: MqttPublication? = null
        var worker: Job? = null
    }

    private val windows = mutableMapOf<String, TxWindow>()
    private var connected = false

    protected abstract fun subscribe(topic: String, qos: Int)
    protected abstract fun publish(topic: String, payload: ByteArray)
    protected abstract fun closeClient()

    protected fun onConnected() {
        synchronized(windows) { connected = true }
        notifyConnectionState(ConnectionState.MQTT_CONNECTED)
        mqttOperation {
            router.subscriptions.forEach { subscribe(it, 0) }
        }
    }

    protected fun receive(topic: String?, payload: ByteArray?) {
        if (topic == null || payload == null) return
        scope.launch {
            router.incoming(topic, payload.decodeToString()).forEach { notifyReceivedData(it) }
        }
    }

    override suspend fun sendData(data: String) {
        val publication = router.outgoing(data) ?: return
        val row = publication.limitedRowId
        if (row == null) {
            withContext(ioDispatcher) { send(publication) }
        } else {
            enqueueLimited(row, publication)
        }
    }

    private fun send(publication: MqttPublication) {
        mqttOperation { publish(publication.topic, publication.payload.toByteArray()) }
    }

    // Keep only the latest change during each cooldown, independently for each widget.
    private fun enqueueLimited(row: String, first: MqttPublication) {
        synchronized(windows) {
            if (!connected) return
            windows[row]?.let {
                it.latest = first
                return
            }
            val window = TxWindow()
            windows[row] = window
            window.worker = scope.launch(ioDispatcher) {
                var next = first
                while (isActive) {
                    send(next)
                    delay(1_000)
                    next = synchronized(windows) {
                        if (windows[row] !== window) return@launch
                        val pending = window.latest
                        if (pending == null) {
                            windows.remove(row)
                            return@launch
                        }
                        window.latest = null
                        pending
                    }
                }
            }
        }
    }

    private fun cancelPending() {
        synchronized(windows) {
            connected = false
            windows.values.forEach { it.worker?.cancel() }
            windows.clear()
        }
    }

    protected fun onDisconnected() {
        cancelPending()
        notifyConnectionState(ConnectionState.MQTT_DISCONNECTED)
    }

    override suspend fun tearDown() = withContext(ioDispatcher) {
        cancelPending()
        try {
            closeClient()
            notifyConnectionState(ConnectionState.MQTT_DISCONNECTED)
        } catch (e: Exception) {
            reportError(e)
        }
    }

    private inline fun mqttOperation(operation: () -> Unit) {
        try {
            operation()
        } catch (e: MqttV3Exception) {
            reportError(e)
        } catch (e: MqttV5Exception) {
            reportError(e)
        }
    }

    private fun reportError(error: Exception) {
        error.printStackTrace()
        notifyConnectionState(ConnectionState.MQTT_ERROR)
    }
}
