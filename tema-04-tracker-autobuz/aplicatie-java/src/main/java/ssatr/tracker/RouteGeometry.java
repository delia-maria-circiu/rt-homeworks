package ssatr.tracker;

import java.util.List;
import ssatr.tracker.Model.Stop;

/**
 * Traseul unui sens al unei linii: punctele traseului (shape), cu distanța cumulată de la
 * început, și stațiile în ordinea parcurgerii. Un punct oarecare (vehicul sau stație) se
 * „proiectează” pe traseu prin cel mai apropiat punct al traseului.
 */
final class RouteGeometry {
    final String tripId;
    final String headsign;
    final List<Stop> stops;
    private final double[] lat;
    private final double[] lon;
    private final double[] cumulative;  // metri de la începutul traseului

    RouteGeometry(String tripId, String headsign, List<Stop> stops, double[][] shape) {
        this.tripId = tripId;
        this.headsign = headsign;
        this.stops = stops;
        if (shape.length < 2) {
            // fără traseu: folosim stațiile ca traseu
            shape = new double[stops.size()][];
            for (int i = 0; i < stops.size(); i++) {
                shape[i] = new double[] {stops.get(i).lat(), stops.get(i).lon()};
            }
        }
        lat = new double[shape.length];
        lon = new double[shape.length];
        cumulative = new double[shape.length];
        for (int i = 0; i < shape.length; i++) {
            lat[i] = shape[i][0];
            lon[i] = shape[i][1];
            if (i > 0) cumulative[i] = cumulative[i - 1] + Geo.distance(lat[i - 1], lon[i - 1], lat[i], lon[i]);
        }
    }

    private int nearestVertex(double la, double lo) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < lat.length; i++) {
            double d = Geo.distance(la, lo, lat[i], lon[i]);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** Poziția punctului pe traseu: metri de la începutul traseului. */
    double positionOf(double la, double lo) {
        return cumulative[nearestVertex(la, lo)];
    }

    /** Cât de departe este punctul de traseu, în metri. */
    double offRoute(double la, double lo) {
        int i = nearestVertex(la, lo);
        return Geo.distance(la, lo, lat[i], lon[i]);
    }

    double positionOfStop(int stopIndex) {
        Stop s = stops.get(stopIndex);
        return positionOf(s.lat(), s.lon());
    }
}