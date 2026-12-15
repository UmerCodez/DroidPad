# MQTT in DroidPad

Choose MQTT v3 or v5 in connection settings. Enter your broker address and port, and use a unique client ID. Both versions support JSON messages and manual topic mapping.

## JSON mode

Leave **Manually specify topics** off to use DroidPad’s JSON protocol.

| Setting | Default | Direction |
| --- | --- | --- |
| **RX Topic** | `DroidPad/feed` | DroidPad receives widget updates here. Use an exact topic without wildcards. |
| **TX Topic** | `DroidPad/Events` | DroidPad publishes widget interactions here. |

Send one JSON object per MQTT message. Formatted JSON can span multiple lines and needs no trailing newline. For widget examples, see [Sending JSON Messages to DroidPad](README.md#sending-json-messages-to-droidpad).

## Manual topic mapping

Enable **Manually specify topics** to override both RX and TX topics. Only mapped widgets exchange messages. Each MQTT payload contains one plain-text UTF-8 value, such as `21.5` or `ON`, without JSON quotes or wrapping.

1. Optionally enter a shared **Topic prefix**.
2. Choose **Add row**. Enter the subscribe topic on the left and the DroidPad variable on the right. Type a widget ID or select one from the dropdown.
3. Open the gear beside the row to configure a publish topic, change on/off values or choose **Delete mapping**.

Use exact topic names. DroidPad looks up each widget’s type when you open the pad. Unmatched IDs stay saved and are ignored until a matching widget exists.

### Example

With the prefix `room`, the slider below receives values on `room/target` and publishes a number such as `21.5` to `room/target/set`.

| Widget | Subscribe topic | Publish topic | Payload |
| --- | --- | --- | --- |
| Gauge | temperature | | Number |
| LED | availability | | Set on to `online` and off to `offline` |
| Slider | target | target/set | Number |
| Switch | power | power/set | `ON` or `OFF` by default |

Gauges and LEDs only receive. For sliders and switches, leave either topic blank for one-way operation. On/off values are case-sensitive. DroidPad ignores unrecognized values.

### Limit outgoing updates

By default, each change publishes immediately. Enable **Limit TX to 1 Hz** in a slider or switch row’s settings to send the first change immediately and then at most one update per second. DroidPad sends only the latest value from each interval and discards pending values on disconnect.

Each row has its own limit, even when two rows publish to the same topic. Incoming messages and JSON mode are unaffected.

Manual mapping starts a clean MQTT session to avoid stale subscriptions. Disable **Manually specify topics** to return to your saved JSON topics.
