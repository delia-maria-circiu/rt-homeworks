package ssatr.tracker;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import ssatr.tracker.Model.Vehicle;

/** Alege autobuzul care vine spre stație și estimează distanța și timpul până la ea. */
final class Tracker {
    private Tracker() {}

    /** found = false dacă niciun vehicul valid nu se apropie de stație. */
    record Estimate(boolean found, String label, long distanceM, long etaS) {
        static Estimate none() {
            return new Estimate(false, null, 0, 0);
        }
    }

    static Estimate estimate(RouteGeometry geo, int stopIndex, Collection<Vehicle> vehicles, Instant now) {
        double stopPos = geo.positionOfStop(stopIndex);
        Vehicle best = null;
        double bestDist = Double.MAX_VALUE;

        for (Vehicle v : vehicles) {
            // doar vehiculele sensului ales; fără trip_id nu știm încotro merge
            if (v.tripId() == null || !v.tripId().equals(geo.tripId)) continue;
            // poziții vechi
            if (Duration.between(v.timestamp(), now).getSeconds() > Config.MAX_POSITION_AGE_S) continue;
            // vehicule care nu sunt pe traseu
            if (geo.offRoute(v.lat(), v.lon()) > Config.MAX_OFF_ROUTE_M) continue;

            double dist = stopPos - geo.positionOf(v.lat(), v.lon());
            if (dist < -Config.PASSED_TOLERANCE_M) continue;   // a trecut deja de stație
            dist = Math.max(dist, 0);
            if (dist < bestDist) {
                bestDist = dist;
                best = v;
            }
        }
        if (best == null) return Estimate.none();
        long eta = Math.round(bestDist / Config.AVG_SPEED_MS);
        return new Estimate(true, best.label(), Math.round(bestDist), eta);
    }
}