package ssatr.tracker;

import java.time.Instant;
import java.util.List;

/** Tipurile de date folosite de aplicație. */
final class Model {
    private Model() {}

    record Direction(String tripId, int directionId, String headsign) {}

    record LineInfo(int routeId, String line, String name, String type, List<Direction> directions) {}

    record Stop(int id, String name, double lat, double lon) {}

    record Vehicle(long id, String label, String tripId, double lat, double lon, Instant timestamp) {}
}