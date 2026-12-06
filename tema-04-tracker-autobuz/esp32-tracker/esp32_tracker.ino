// Tracker personal de autobuz pe ESP32-C3 Super Mini.
//
// Aplicația Java alege autobuzul care vine spre stația utilizatorului (din pozițiile reale,
// primite prin RabbitMQ) și trimite plăcii, la 5 s, distanța și timpul estimat. Placa
// decide ce arată LED-ul (cât de aproape e autobuzul și când trebuie să plece utilizatorul
// spre stație) și transmite aplicației confirmarea de la butonul BOOT ("am urcat").
//
//   ISR BOOT ---------+
//                     +--(button_queue)--> task sporadic buton --> events: CONFIRM
//   (apăsare) --------+
//
//   command_received --(cmd_queue)--> task aperiodic comenzi --+
//                                                              v
//                                                 [ starea trackerului ] <-- mutex
//                                                     |               |
//                                                     v               v
//                                        task periodic LED     task periodic heartbeat
//                                        (T = 50 ms)           (T = 5 s) --> events: ALIVE
//
// Comenzi primite (topic "commands", maximum 63 de caractere):
//   CFG;<mers_s>          începe o urmărire nouă; mers_s = secundele de mers până la stație
//   BUS;<dist_m>;<eta_s>  cel mai apropiat autobuz: distanța și timpul estimat până la stație
//   NONE                  niciun autobuz care se apropie
//
// Mesaje trimise (topic "events"):
//   <id>;<timestamp>;ALIVE;<mod>;<eta_ramas_s>   la fiecare 5 s
//   <id>;<timestamp>;CONFIRM                      la apăsarea BOOT
//
// Placa: ESP32C3 Dev Module, USB CDC On Boot: Enabled. Serial Monitor: 115200 baud.

#include "config.h"
#include "connection.h"

// Modurile LED-ului (ce înseamnă fiecare, vezi README.md)
enum Mode {
    MODE_NO_DATA,      // aplicația nu mai trimite nimic
    MODE_NO_BUS,       // aplicația nu găsește niciun autobuz care se apropie
    MODE_FAR,          // autobuzul e departe: ai timp
    MODE_APPROACHING,  // se apropie: pregătește-te
    MODE_LEAVE_NOW,    // pleacă acum spre stație
    MODE_ARRIVING,     // autobuzul e (aproape) la stație
    MODE_BOARDED       // ai confirmat că ai urcat
};
const char* const MODE_NAMES[] = {"NO_DATA", "NO_BUS", "FAR", "APPROACHING", "LEAVE_NOW", "ARRIVING", "BOARDED"};

// Starea trackerului, partajată de taskuri și protejată de mutex
struct TrackerState {
    bool has_update;        // am primit vreodată BUS sau NONE
    bool has_bus;           // ultimul mesaj a fost BUS (nu NONE)
    uint32_t eta_s;         // timpul estimat din ultimul BUS
    uint32_t updated_ms;    // millis() când a sosit ultimul BUS/NONE
    uint32_t walk_s;        // secundele de mers până la stație (din CFG)
    bool boarded;           // utilizatorul a confirmat că a urcat
    uint32_t boarded_ms;    // millis() la confirmare
};
TrackerState state;
SemaphoreHandle_t state_mutex;

// Comanda primită, pusă în coadă de command_received()
struct Command {
    char text[COMMAND_MAX_LEN];
};
QueueHandle_t cmd_queue;

// Apăsarea butonului, cu momentul ei (pus de ISR)
struct ButtonPress {
    uint32_t t_ms;
};
QueueHandle_t button_queue;

// Priorități (între 2 și 19). Periodicele după Rate Monotonic: LED 50 ms > heartbeat 5000 ms.
// Sporadicul (buton, interval minim 1000 ms) se află între ele. Aperiodicul de comenzi are
// prioritate medie: lucrează puțin și trebuie să preia repede mesajul, ca să nu se umple coada.
const UBaseType_t PRIO_LED = 5;
const UBaseType_t PRIO_BUTTON = 4;
const UBaseType_t PRIO_COMMAND = 3;
const UBaseType_t PRIO_HEARTBEAT = 2;

// Decide modul LED-ului din starea copiată. Fără tipuri definite în schiță în semnătură
// (Arduino generează prototipurile funcțiilor înaintea lor).
// eta_left = secundele rămase până la autobuz, scăzând cât a trecut de la ultimul mesaj.
int compute_mode(bool has_update, bool has_bus, uint32_t eta_s, uint32_t walk_s, bool boarded,
                 uint32_t age_ms, int32_t* eta_left) {
    *eta_left = (int32_t)eta_s - (int32_t)(age_ms / 1000);
    if (boarded) return MODE_BOARDED;
    if (!has_update || age_ms > DATA_TIMEOUT_MS) return MODE_NO_DATA;
    if (!has_bus) return MODE_NO_BUS;
    if (*eta_left <= ARRIVING_S) return MODE_ARRIVING;
    if (*eta_left <= (int32_t)walk_s) return MODE_LEAVE_NOW;
    if (*eta_left <= (int32_t)walk_s + APPROACH_MARGIN_S) return MODE_APPROACHING;
    return MODE_FAR;
}

// ---------------------------------------------------------------- task periodic: LED

// LED aprins pe LOW. Tiparele (t = millis()):
//   FAR          1 Hz        (500 ms aprins, 500 ms stins)
//   APPROACHING  2 Hz        (250 / 250)
//   LEAVE_NOW    5 Hz        (100 / 100)
//   ARRIVING     aprins continuu
//   NO_BUS       un puls scurt la 3 s
//   NO_DATA      două pulsuri scurte la 3 s
//   BOARDED      5 clipiri rapide la confirmare, apoi stins
void led_task(void* arg) {
    TickType_t last_wake = xTaskGetTickCount();
    for (;;) {
        xSemaphoreTake(state_mutex, portMAX_DELAY);
        TrackerState s = state;
        xSemaphoreGive(state_mutex);

        uint32_t now = millis();
        int32_t eta_left;
        int mode = compute_mode(s.has_update, s.has_bus, s.eta_s, s.walk_s, s.boarded, now - s.updated_ms, &eta_left);

        bool on = false;
        switch (mode) {
            case MODE_FAR:         on = (now % 1000) < 500; break;
            case MODE_APPROACHING: on = (now % 500) < 250; break;
            case MODE_LEAVE_NOW:   on = (now % 200) < 100; break;
            case MODE_ARRIVING:    on = true; break;
            case MODE_NO_BUS:      on = (now % 3000) < 100; break;
            case MODE_NO_DATA: {
                uint32_t m = now % 3000;
                on = (m < 100) || (m >= 250 && m < 350);
                break;
            }
            case MODE_BOARDED:     on = (now - s.boarded_ms) < 1000 && ((now - s.boarded_ms) % 200) < 100; break;
        }
        digitalWrite(LED_PIN, on ? LOW : HIGH);

        xTaskDelayUntil(&last_wake, pdMS_TO_TICKS(LED_PERIOD_MS));
    }
}

// ---------------------------------------------------------------- task periodic: heartbeat

// La fiecare 5 s spune aplicației că placa trăiește și în ce mod este. Primul mesaj îi
// spune aplicației și ID-ul plăcii (din topic).
void heartbeat_task(void* arg) {
    TickType_t last_wake = xTaskGetTickCount();
    for (;;) {
        xSemaphoreTake(state_mutex, portMAX_DELAY);
        TrackerState s = state;
        xSemaphoreGive(state_mutex);

        int32_t eta_left;
        int mode = compute_mode(s.has_update, s.has_bus, s.eta_s, s.walk_s, s.boarded, millis() - s.updated_ms, &eta_left);

        char msg[96];
        snprintf(msg, sizeof(msg), "%s;%lld;ALIVE;%s;%ld", DEVICE_ID, (long long)epoch_ms(), MODE_NAMES[mode], (long)eta_left);
        mqtt_publish("events", msg);

        xTaskDelayUntil(&last_wake, pdMS_TO_TICKS(HEARTBEAT_PERIOD_MS));
    }
}

// ---------------------------------------------------------------- task aperiodic: comenzi

// Preia comenzile puse în coadă de command_received() și actualizează starea.
void command_task(void* arg) {
    Command c;
    for (;;) {
        xQueueReceive(cmd_queue, &c, portMAX_DELAY);

        unsigned int a = 0, b = 0;
        if (sscanf(c.text, "BUS;%u;%u", &a, &b) == 2) {
            xSemaphoreTake(state_mutex, portMAX_DELAY);
            state.has_update = true;
            state.has_bus = true;
            state.eta_s = b;
            state.updated_ms = millis();
            xSemaphoreGive(state_mutex);
            Serial.printf("[cmd] autobuz la %u m, ~%u s\n", a, b);
        } else if (strcmp(c.text, "NONE") == 0) {
            xSemaphoreTake(state_mutex, portMAX_DELAY);
            state.has_update = true;
            state.has_bus = false;
            state.updated_ms = millis();
            xSemaphoreGive(state_mutex);
            Serial.println("[cmd] niciun autobuz");
        } else if (sscanf(c.text, "CFG;%u", &a) == 1) {
            xSemaphoreTake(state_mutex, portMAX_DELAY);
            state.walk_s = a;
            state.boarded = false;  // urmărire nouă
            xSemaphoreGive(state_mutex);
            Serial.printf("[cmd] urmărire nouă, mers până la stație: %u s\n", a);
        } else {
            Serial.printf("[cmd] comandă necunoscută, ignorată: %s\n", c.text);
        }
    }
}

// ---------------------------------------------------------------- task sporadic: buton

// Se execută la fiecare apăsare acceptată (interval minim MIN_INTERARRIVAL_MS). Apăsările
// prea dese (bounce) se resping. Confirmarea "am urcat" ajunge la aplicație.
void button_task(void* arg) {
    uint32_t last_accepted = 0;
    bool have_last = false;
    ButtonPress p;
    for (;;) {
        xQueueReceive(button_queue, &p, portMAX_DELAY);

        if (have_last && (int32_t)(p.t_ms - last_accepted) < (int32_t)MIN_INTERARRIVAL_MS) {
            Serial.println("[buton] apăsare respinsă (prea devreme)");
            continue;
        }
        last_accepted = p.t_ms;
        have_last = true;

        xSemaphoreTake(state_mutex, portMAX_DELAY);
        state.boarded = true;
        state.boarded_ms = millis();
        xSemaphoreGive(state_mutex);

        char msg[64];
        snprintf(msg, sizeof(msg), "%s;%lld;CONFIRM", DEVICE_ID, (long long)epoch_ms());
        mqtt_publish("events", msg);
        Serial.println("[buton] confirmare trimisă: ai urcat în autobuz");
    }
}

// Rutina de întrerupere a butonului BOOT: doar pune apăsarea în coadă.
void IRAM_ATTR button_isr(void) {
    ButtonPress p;
    p.t_ms = xTaskGetTickCountFromISR() * portTICK_PERIOD_MS;
    BaseType_t woken = pdFALSE;
    xQueueSendFromISR(button_queue, &p, &woken);
    portYIELD_FROM_ISR(woken);
}

// Apelată de clientul MQTT pentru fiecare comandă primită: doar o pune în coadă, fără blocare.
void command_received(const char* text) {
    Command c;
    strncpy(c.text, text, sizeof(c.text) - 1);
    c.text[sizeof(c.text) - 1] = '\0';
    if (xQueueSend(cmd_queue, &c, 0) != pdTRUE) {
        Serial.println("[mqtt] coada de comenzi plină, comandă pierdută");
    }
}

void setup() {
    Serial.begin(115200);
    Serial.setTxTimeoutMs(0);
    uint32_t t = millis();
    while (!Serial && millis() - t < 3000) delay(10);
    delay(200);
    Serial.println();
    Serial.printf("=== tema 04: STUDENT %s, DEVICE_ID %s ===\n", STUDENT, DEVICE_ID);

    pinMode(LED_PIN, OUTPUT);
    digitalWrite(LED_PIN, HIGH);  // LED stins
    pinMode(BUTTON_PIN, INPUT_PULLUP);

    wifi_connect();
    time_sync();

    // starea, mutexul și cozile, înainte de mqtt_start(): de acolo pot sosi comenzi
    memset(&state, 0, sizeof(state));
    state.walk_s = 180;  // până vine CFG de la aplicație
    state_mutex = xSemaphoreCreateMutex();
    cmd_queue = xQueueCreate(8, sizeof(Command));
    button_queue = xQueueCreate(10, sizeof(ButtonPress));

    mqtt_start();

    xTaskCreate(led_task, "led", 4096, NULL, PRIO_LED, NULL);
    xTaskCreate(button_task, "button", 4096, NULL, PRIO_BUTTON, NULL);
    xTaskCreate(command_task, "command", 4096, NULL, PRIO_COMMAND, NULL);
    xTaskCreate(heartbeat_task, "heartbeat", 4096, NULL, PRIO_HEARTBEAT, NULL);
    attachInterrupt(digitalPinToInterrupt(BUTTON_PIN), button_isr, FALLING);
}

void loop() {
    // Totul se face în taskuri.
    delay(1000);
}