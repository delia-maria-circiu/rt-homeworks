package ssatr.tracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import ssatr.tracker.Model.Direction;
import ssatr.tracker.Model.LineInfo;
import ssatr.tracker.Model.Stop;

/** Clientul API-ului REST: liniile, traseele și stațiile. Datele se citesc o singură dată. */
final class ApiClient {
    private final HttpClient http = HttpClient.newHttpClient();

    private JsonObject get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(Config.API_URL + path))
                .header("X-API-Key", Config.API_KEY)
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("API " + path + " a răspuns " + response.statusCode() + ": " + response.body());
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    List<LineInfo> lines() throws IOException, InterruptedException {
        JsonObject root = get("/api/lines");
        List<LineInfo> result = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray("lines")) {
            JsonObject o = e.getAsJsonObject();
            List<Direction> dirs = new ArrayList<>();
            if (o.has("directions") && o.get("directions").isJsonArray()) {
                for (JsonElement d : o.getAsJsonArray("directions")) {
                    JsonObject dobj = d.getAsJsonObject();
                    dirs.add(new Direction(str(dobj, "trip_id"), num(dobj, "direction_id"), str(dobj, "headsign")));
                }
            }
            result.add(new LineInfo(num(o, "route_id"), str(o, "line"), str(o, "name"), str(o, "type"), dirs));
        }
        return result;
    }

    /** Traseul și stațiile sensului cu trip_id dat, din linia route_id. */
    RouteGeometry geometry(int routeId, String tripId) throws IOException, InterruptedException {
        JsonObject root = get("/api/line?route_id=" + routeId);
        for (JsonElement e : root.getAsJsonArray("directions")) {
            JsonObject d = e.getAsJsonObject();
            if (!tripId.equals(str(d, "trip_id"))) continue;

            List<Stop> stops = new ArrayList<>();
            for (JsonElement s : d.getAsJsonArray("stops")) {
                JsonObject so = s.getAsJsonObject();
                stops.add(new Stop(num(so, "id"), str(so, "name"), so.get("lat").getAsDouble(), so.get("lon").getAsDouble()));
            }
            JsonArray shapeJson = d.has("shape") && d.get("shape").isJsonArray() ? d.getAsJsonArray("shape") : new JsonArray();
            double[][] shape = new double[shapeJson.size()][];
            for (int i = 0; i < shape.length; i++) {
                JsonArray p = shapeJson.get(i).getAsJsonArray();
                shape[i] = new double[] {p.get(0).getAsDouble(), p.get(1).getAsDouble()};
            }
            return new RouteGeometry(tripId, str(d, "headsign"), stops, shape);
        }
        throw new IOException("Sensul " + tripId + " nu există în linia " + routeId);
    }

    static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e == null || e.isJsonNull()) ? null : e.getAsString();
    }

    static int num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e == null || e.isJsonNull()) ? -1 : e.getAsInt();
    }
}