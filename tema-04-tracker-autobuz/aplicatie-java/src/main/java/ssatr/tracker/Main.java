package ssatr.tracker;

import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import ssatr.tracker.Model.Direction;
import ssatr.tracker.Model.LineInfo;
import ssatr.tracker.Model.Stop;

/** Aplicația consolă: alegi linia, sensul și stația; apoi urmărește autobuzul și anunță placa. */
public final class Main {
    private static final DateTimeFormatter HHMMSS = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) throws Exception {
        String missing = Config.missing();
        if (missing != null) {
            System.err.println(missing);
            System.err.println("Vezi README.md, secțiunea \"Cum se rulează\".");
            return;
        }

        Scanner in = new Scanner(System.in);
        ApiClient api = new ApiClient();

        System.out.println("Se citesc liniile...");
        List<LineInfo> lines = api.lines();

        LineInfo line = chooseLine(in, lines);
        Direction dir = chooseDirection(in, line);
        RouteGeometry geo = api.geometry(line.routeId(), dir.tripId());
        int stopIndex = chooseStop(in, geo.stops);
        int walkS = readInt(in, "Cât durează să ajungi pe jos la stație, în secunde", 0, 3600, 180);

        System.out.printf("%nUrmăresc linia %s spre %s, stația \"%s\"; mers până la stație: %d s.%n",
                line.line(), dir.headsign(), geo.stops.get(stopIndex).name(), walkS);

        try (VehicleFeed feed = new VehicleFeed(); BoardLink board = new BoardLink()) {
            feed.start();
            board.start();

            System.out.println("Aștept placa (pornită și conectată la Wi-Fi)...");
            if (!board.waitForDevice(20_000)) {
                System.err.println("Placa nu a apărut în 20 s. Verifică STUDENT (același în config.h și aici),"
                        + " Wi-Fi-ul plăcii și Serial Monitor, sau setează DEVICE_ID.");
                return;
            }
            System.out.println("Placă: " + board.deviceId());

            // CFG se trimite cu retain: placa îl primește și după o repornire
            board.send("CFG;" + walkS, true);
            System.out.println("Gata. Apasă BOOT pe placă când urci în autobuz. Ctrl+C oprește aplicația.\n");

            while (!board.isConfirmed()) {
                Tracker.Estimate est = Tracker.estimate(geo, stopIndex, feed.snapshot(), Instant.now());
                String stamp = LocalTime.now().format(HHMMSS);
                if (est.found()) {
                    board.send("BUS;" + est.distanceM() + ";" + est.etaS(), false);
                    System.out.printf(Locale.ROOT, "[%s] autobuz %s: %d m, ~%d s (flotă cunoscută: %d vehicule)%s%n",
                            stamp, est.label(), est.distanceM(), est.etaS(), feed.snapshot().size(),
                            est.etaS() <= walkS ? "  -> PLEACĂ ACUM" : "");
                } else {
                    board.send("NONE", false);
                    System.out.printf("[%s] niciun autobuz care se apropie (flotă cunoscută: %d vehicule, %d mesaje)%n",
                            stamp, feed.snapshot().size(), feed.messageCount());
                }
                if (!board.boardAlive()) {
                    System.out.println("        atenție: placa nu a mai dat semne de viață de 15 s");
                }
                Thread.sleep(Config.UPDATE_PERIOD_MS);
            }
            System.out.println("\nConfirmare de la placă (BOOT): ai urcat în autobuz. Urmărirea s-a oprit. Drum bun!");
        }
    }

    // ---------------------------------------------------------------- alegerea liniei, sensului, stației

    private static LineInfo chooseLine(Scanner in, List<LineInfo> lines) {
        while (true) {
            System.out.print("Linia (de exemplu 24B, M26, 1): ");
            String text = in.nextLine().trim();
            List<LineInfo> found = new ArrayList<>();
            for (LineInfo l : lines) {
                if (l.line() != null && l.line().equalsIgnoreCase(text)) found.add(l);
            }
            if (found.isEmpty()) {
                System.out.println("Nu există linia \"" + text + "\".");
                continue;
            }
            if (found.size() == 1) return found.get(0);
            // există linii cu același număr: le deosebim după nume
            for (int i = 0; i < found.size(); i++) {
                System.out.printf("  %d. %s (%s)%n", i + 1, found.get(i).name(), found.get(i).type());
            }
            int pick = readInt(in, "Care dintre ele", 1, found.size(), 1);
            return found.get(pick - 1);
        }
    }

    private static Direction chooseDirection(Scanner in, LineInfo line) {
        List<Direction> dirs = line.directions();
        if (dirs.isEmpty()) throw new IllegalStateException("Linia nu are sensuri");
        for (int i = 0; i < dirs.size(); i++) {
            System.out.printf("  %d. spre %s%n", i + 1, dirs.get(i).headsign());
        }
        int pick = readInt(in, "Sensul", 1, dirs.size(), 1);
        return dirs.get(pick - 1);
    }

    private static int chooseStop(Scanner in, List<Stop> stops) {
        List<Integer> shown = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) shown.add(i);
        while (true) {
            for (int k = 0; k < shown.size(); k++) {
                System.out.printf("  %2d. %s%n", shown.get(k) + 1, stops.get(shown.get(k)).name());
            }
            System.out.print("Numărul stației, sau o parte din nume ca să filtrezi: ");
            String text = in.nextLine().trim();
            try {
                int n = Integer.parseInt(text);
                if (n >= 1 && n <= stops.size()) return n - 1;
                System.out.println("Număr în afara listei.");
            } catch (NumberFormatException e) {
                shown.clear();
                for (int i = 0; i < stops.size(); i++) {
                    if (stops.get(i).name().toLowerCase().contains(text.toLowerCase())) shown.add(i);
                }
                if (shown.isEmpty()) {
                    System.out.println("Nicio stație nu conține \"" + text + "\".");
                    for (int i = 0; i < stops.size(); i++) shown.add(i);
                }
            }
        }
    }

    private static int readInt(Scanner in, String prompt, int min, int max, int fallback) {
        while (true) {
            System.out.printf("%s [%d-%d, Enter = %d]: ", prompt, min, max, fallback);
            String text = in.nextLine().trim();
            if (text.isEmpty()) return fallback;
            try {
                int n = Integer.parseInt(text);
                if (n >= min && n <= max) return n;
            } catch (NumberFormatException ignored) {
                // cerem din nou
            }
            System.out.println("Valoare invalidă.");
        }
    }
}