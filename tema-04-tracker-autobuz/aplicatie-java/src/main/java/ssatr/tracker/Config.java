package ssatr.tracker;

/**
 * Setările aplicației. Cheia API, contul RabbitMQ și numele studentului se citesc din
 * variabile de mediu, ca să nu ajungă pe GitHub.
 */
final class Config {
    private Config() {}

    /** Obligatoriu: identic cu STUDENT din config.h al plăcii. */
    static final String STUDENT = env("STUDENT", "");

    // API REST (liniile și stațiile)
    static final String API_URL = env("URL_APLICATIE", "https://control.aut.utcluj.ro/publictransport");
    static final String API_KEY = env("CHEIE_API", "");

    // RabbitMQ (pozițiile vehiculelor)
    static final String RABBIT_HOST = env("RABBIT_HOST", "control.aut.utcluj.ro");
    static final int RABBIT_PORT = Integer.parseInt(env("RABBIT_PORT", "11156"));
    static final String RABBIT_USER = env("RABBIT_USER", "");
    static final String RABBIT_PASS = env("RABBIT_PASS", "");
    static final String RABBIT_VHOST = env("RABBIT_VHOST", "/");
    static final String EXCHANGE = "cluj.vehicles";

    // MQTT (spre placă)
    static final String MQTT_URI = env("MQTT_URI", "tcp://control.aut.utcluj.ro:11188");
    /** Opțional: ID-ul plăcii (ex. esp32-a1b2c3). Dacă lipsește, se află din mesajele plăcii. */
    static final String DEVICE_ID = env("DEVICE_ID", "");

    // Parametrii estimării
    /** Viteza medie presupusă a autobuzului, în m/s (18 km/h), pentru estimarea timpului. */
    static final double AVG_SPEED_MS = Double.parseDouble(env("AVG_SPEED_MS", "5.0"));
    /** O poziție mai veche de atât (secunde) este ignorată. */
    static final long MAX_POSITION_AGE_S = 120;
    /** Un vehicul mai departe de traseu de atât (metri) nu este luat în calcul. */
    static final double MAX_OFF_ROUTE_M = 150;
    /** Cât timp după stație mai considerăm vehiculul „încă la stație” (metri). */
    static final double PASSED_TOLERANCE_M = 50;
    /** La cât timp se recalculează și se trimite starea către placă. */
    static final long UPDATE_PERIOD_MS = 5000;

    static String env(String name, String fallback) {
        String v = System.getenv(name);
        return (v == null || v.isBlank()) ? fallback : v.trim();
    }

    /** Verifică variabilele obligatorii; întoarce un mesaj de eroare sau null. */
    static String missing() {
        StringBuilder sb = new StringBuilder();
        if (STUDENT.isEmpty()) sb.append(" STUDENT");
        if (API_KEY.isEmpty()) sb.append(" CHEIE_API");
        if (RABBIT_USER.isEmpty()) sb.append(" RABBIT_USER");
        if (RABBIT_PASS.isEmpty()) sb.append(" RABBIT_PASS");
        return sb.length() == 0 ? null : "Lipsesc variabilele de mediu:" + sb;
    }
}