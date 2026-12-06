package ssatr.tracker;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Legătura cu placa, prin MQTT.
 *   aplicație -> placă : ssatr/STUDENT/devices/DEVICE_ID/commands   (CFG, BUS, NONE)
 *   placă -> aplicație : ssatr/STUDENT/devices/DEVICE_ID/events     (HELLO/ALIVE, CONFIRM)
 */
final class BoardLink implements AutoCloseable {
    private static final String EVENTS_FILTER = "ssatr/" + Config.STUDENT + "/devices/+/events";

    private final MqttClient client;
    private volatile String deviceId = Config.DEVICE_ID.isEmpty() ? null : Config.DEVICE_ID;
    private final AtomicBoolean confirmed = new AtomicBoolean(false);
    private volatile long lastEventMs;

    BoardLink() throws MqttException {
        client = new MqttClient(Config.MQTT_URI, Config.STUDENT + "-tracker-app", new MemoryPersistence());
    }

    void start() throws MqttException {
        client.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                try {
                    client.subscribe(EVENTS_FILTER, 1);   // abonare la fiecare (re)conectare
                } catch (MqttException e) {
                    System.err.println("[mqtt] abonare eșuată: " + e.getMessage());
                }
            }

            @Override
            public void connectionLost(Throwable cause) {
                System.err.println("[mqtt] conexiune pierdută, se reîncearcă");
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                onEvent(topic, new String(message.getPayload(), StandardCharsets.UTF_8));
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) { }
        });
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
        client.connect(options);
    }

    /** topic: ssatr/STUDENT/devices/DEVICE_ID/events; text: DEVICE_ID;timestamp;TIP[;...] */
    private void onEvent(String topic, String text) {
        String[] parts = topic.split("/");
        if (parts.length < 5) return;
        if (deviceId == null) {
            deviceId = parts[3];
            System.out.println("[mqtt] placă descoperită: " + deviceId);
        } else if (!deviceId.equals(parts[3])) {
            return;   // altă placă
        }
        lastEventMs = System.currentTimeMillis();
        String[] f = text.split(";");
        if (f.length >= 3 && f[2].equals("CONFIRM")) {
            confirmed.set(true);
        }
    }

    /** Așteaptă să afle ID-ul plăcii (din mesajele ei); false dacă nu apare în timpul dat. */
    boolean waitForDevice(long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (deviceId == null && System.currentTimeMillis() < end) Thread.sleep(200);
        return deviceId != null;
    }

    String deviceId() {
        return deviceId;
    }

    /** Placa a trimis ceva în ultimele 15 s? (ALIVE vine la 5 s) */
    boolean boardAlive() {
        return System.currentTimeMillis() - lastEventMs < 15_000;
    }

    boolean isConfirmed() {
        return confirmed.get();
    }

    /** Comanda către placă (max. 63 de caractere: atât citește placa). */
    void send(String text, boolean retained) throws MqttException {
        String topic = "ssatr/" + Config.STUDENT + "/devices/" + deviceId + "/commands";
        MqttMessage m = new MqttMessage(text.getBytes(StandardCharsets.UTF_8));
        m.setQos(1);
        m.setRetained(retained);
        client.publish(topic, m);
    }

    @Override
    public void close() {
        try {
            if (client.isConnected()) client.disconnect();
            client.close();
        } catch (MqttException ignored) {
            // la oprire nu mai contează
        }
    }
}