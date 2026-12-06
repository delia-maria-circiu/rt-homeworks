package ssatr.tracker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import ssatr.tracker.Model.Vehicle;

/**
 * Consumă pozițiile vehiculelor din exchange-ul fanout cluj.vehicles, printr-o coadă
 * temporară proprie (nu din coada comună ctp.cluj.vehicles). Păstrează ultima poziție a
 * fiecărui vehicul.
 */
final class VehicleFeed implements AutoCloseable {
    private final Map<Long, Vehicle> latest = new ConcurrentHashMap<>();
    private Connection connection;
    private Channel channel;
    private volatile long messages;

    void start() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(Config.RABBIT_HOST);
        factory.setPort(Config.RABBIT_PORT);
        factory.setUsername(Config.RABBIT_USER);
        factory.setPassword(Config.RABBIT_PASS);
        factory.setVirtualHost(Config.RABBIT_VHOST);

        connection = factory.newConnection();
        channel = connection.createChannel();
        channel.exchangeDeclare(Config.EXCHANGE, "fanout");   // exact așa: nedurabil
        String queue = channel.queueDeclare().getQueue();     // coadă temporară, doar a noastră
        channel.queueBind(queue, Config.EXCHANGE, "");
        channel.basicConsume(queue, true, (tag, message) ->
                onMessage(new String(message.getBody(), StandardCharsets.UTF_8)), tag -> { });
    }

    /** Un mesaj = un vehicul, în JSON. Mesajele incomplete sau stricate se ignoră. */
    private void onMessage(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (isMissing(o, "id") || isMissing(o, "lat") || isMissing(o, "lon") || isMissing(o, "timestamp")) return;
            Vehicle v = new Vehicle(
                    o.get("id").getAsLong(),
                    ApiClient.str(o, "label"),
                    ApiClient.str(o, "trip_id"),          // poate lipsi
                    o.get("lat").getAsDouble(),
                    o.get("lon").getAsDouble(),
                    Instant.parse(o.get("timestamp").getAsString()));
            messages++;
            // păstrăm doar poziția cea mai nouă a fiecărui vehicul
            latest.merge(v.id(), v, (old, nou) -> nou.timestamp().isBefore(old.timestamp()) ? old : nou);
        } catch (RuntimeException e) {
            // mesaj invalid: îl ignorăm
        }
    }

    private static boolean isMissing(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull();
    }

    List<Vehicle> snapshot() {
        return new ArrayList<>(latest.values());
    }

    long messageCount() {
        return messages;
    }

    @Override
    public void close() {
        try {
            if (channel != null && channel.isOpen()) channel.close();
            if (connection != null && connection.isOpen()) connection.close();
        } catch (Exception ignored) {
            // la oprire nu mai contează
        }
    }
}