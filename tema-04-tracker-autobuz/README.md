# Tema 04 – Tracker personal de autobuz pe ESP32-C3

**Tehnologii:** ESP32-C3 Super Mini, Arduino IDE, FreeRTOS, MQTT, RabbitMQ, Java 17+
**Termen de predare:** _de stabilit_

## Obiective

După rezolvarea temei, veți putea să:

- consumați un flux de date reale dintr-un **exchange fanout RabbitMQ**;
- legați două sisteme de mesagerie: **RabbitMQ** pe partea de server și **MQTT** spre dispozitiv;
- proiectați singuri taskurile **FreeRTOS** ale unui dispozitiv și să le justificați alegerea;
- descrieți arhitectura unui sistem construit de voi, cu o diagramă.

## Problema

Construiți un **tracker personal de autobuz**: o placă ESP32-C3 care îl ajută pe utilizator să urmărească autobuzul dorit, cât de aproape este de stația lui și când trebuie să plece spre ea.

Ce face utilizatorul:

1. Alege într-o aplicație Java **linia** și **stația** pe care vrea să le urmărească.
2. Urmărește pe LED-ul plăcii cât de aproape este autobuzul.
3. Când urcă în autobuz, confirmă din butonul **BOOT**.

Datele sunt reale: pozițiile vehiculelor CTP Cluj, actualizate cam la 20 de secunde.

> **Notă:** Enunțul acestei teme este **deliberat sumar**. Spre deosebire de temele anterioare, nu primiți un proiect de start și nici o specificație detaliată. Funcționalitatea concretă a tracker-ului o propuneți voi: ce vede utilizatorul, ce înseamnă LED-ul și butonul, ce calculează aplicația și ce calculează placa, cum arată mesajele și cum împărțiți aplicația de pe placă în taskuri. Descrieți ce ați ales și de ce în documentația soluției.

```mermaid
flowchart LR
    L["CTP Cluj live<br/>(serverul cursului)"]
    R(("RabbitMQ<br/>control.aut.utcluj.ro:11156"))
    J["Aplicația Java<br/>(voi)"]
    B(("Broker MQTT<br/>control.aut.utcluj.ro:11188"))
    E["ESP32-C3 Super Mini<br/>(voi)"]

    L -- "exchange cluj.vehicles" --> R
    R -- "poziții vehicule" --> J
    L -- "API REST: linii, stații" --> J
    J <--> B
    B <--> E
```

## Sursa de date

Aplicația **CTP Cluj live** rulează pe serverul cursului și publică pozițiile vehiculelor în timp real. Harta este la <https://control.aut.utcluj.ro/publictransport/>.

**Cheia API și contul RabbitMQ le primiți la laborator. Nu le urcați pe GitHub.**

| Ce | Unde | Observații |
|----|------|------------|
| pozițiile vehiculelor | RabbitMQ: brokerul `control.aut.utcluj.ro`, portul `11156`, exchange-ul `cluj.vehicles` (`fanout`, nedurabil) | vă creați propria coadă și o legați de exchange; fiecare mesaj este un vehicul, în JSON, cu linia, poziția, viteza și momentul raportării |
| liniile | API REST: `https://control.aut.utcluj.ro/publictransport/api/lines` | cheia în headerul `X-API-Key` |
| traseul și stațiile unei linii | API REST: `/api/line?route_id=N` | la fel |

**Nu consumați din coada `ctp.cluj.vehicles`**: este comună, iar dacă mai mulți colegi citesc din ea în același timp, își împart mesajele și niciunul nu vede toată flota.

Datele reale au imperfecțiuni: poziții vechi, câmpuri lipsă, vehicule care dispar.

Pentru o descriere completă a aplicației **CTP Cluj live** există [ghidul de integrare](docs/ghid-integrare.md): toate endpoint-urile API-ului REST, toate destinațiile RabbitMQ (inclusiv parcările), câmpurile mesajelor și exemple Java de conectare. **Ghidul nu este necesar pentru rezolvarea temei**: ce vă trebuie este în tabelul de mai sus. A fost adăugat pentru a evidenția toate capabilitățile aplicației; oricare dintre aceste API-uri poate fi folosit, dar nu este obligatoriu.

## Resurse puse la dispoziție

- **RabbitMQ în Java:** [demo-rabbitmq](https://github.com/automatica-cluj/curs-ssatr-ia-v5/tree/main/exemple_curs/demo-rabbitmq), din exemplele cursului: un producător și doi consumatori pe un exchange fanout. Exemplul pornește un RabbitMQ local în Docker; pentru temă vă conectați la brokerul cursului.
- **MQTT în Java:** [`exemple/02-mqtt/`](../tema-01-iot-mqtt/exemple/02-mqtt/) din tema 01.
- **MQTT și taskuri pe ESP32-C3:** temele [02](../tema-02-esp32-mqtt/) și [03](../tema-03-semafor-simplu/). Partea de comunicație din scheletele lor (`connection.h`, `connection.cpp`: Wi-Fi, ora prin SNTP, MQTT) o puteți refolosi.
- **Exemple FreeRTOS:** [rt-labs-esp32c3](https://github.com/automatica-cluj/rt-labs-esp32c3), în primul rând laboratorul 6 (`lab6-task-patterns`).

## Cerințe

### 1. Aplicația Java

- Utilizatorul alege linia și stația din datele reale.
- Pozițiile vehiculelor se iau din **RabbitMQ**, printr-o coadă proprie legată de `cluj.vehicles`.
- Comunicarea cu placa se face prin **MQTT**, pe brokerul cursului, cu topic-urile sub `ssatr/<student>/`.

### 2. Tracker-ul ESP32-C3

- Aplicația de pe placă este organizată în **taskuri FreeRTOS**.
- Butonul BOOT se tratează printr-o **rutină de întrerupere**.
- LED-ul și butonul au o semnificație clară, aleasă de voi și descrisă în documentație.

### 3. Funcționarea completă

Sistemul trebuie să funcționeze cap-coadă: după alegerea liniei și a stației, tracker-ul urmărește o linie reală, iar confirmarea din butonul BOOT ajunge la aplicația Java.

### 4. Documentația

Un `README.md` care descrie soluția: arhitectura (cu o diagramă), mesajele MQTT, taskurile de pe placă, ce înseamnă LED-ul și butonul, cum se rulează.

## Predare

Soluția se află în fork-ul vostru, în folderul `tema-04-tracker-autobuz/`:

```
tema-04-tracker-autobuz/
└── solutie/
    ├── README.md             # documentația
    ├── aplicatie-java/       # proiectul Maven
    └── esp32_tracker/        # schița Arduino
```

**Nu urcați în fork cheia API, parola RabbitMQ sau parola rețelei voastre Wi-Fi.**

După push, adăugați commit ID-ul soluției (`git rev-parse HEAD`) ca **comentariu** la assignment-ul temei din **Microsoft Teams** și apăsați **Turn in**. Detalii în [README-ul principal](../README.md#predare).

## Bibliografie

- Cursul: [2.3 Eliberare periodică](https://control.aut.utcluj.ro:8030/part-02-time/03-periodic-release/), [3.2 Modelul de task](https://control.aut.utcluj.ro:8030/part-03-scheduling/02-task-model/)
- [RabbitMQ: Publish/Subscribe în Java](https://www.rabbitmq.com/tutorials/tutorial-three-java)
- [rt-labs-esp32c3](https://github.com/automatica-cluj/rt-labs-esp32c3): laboratorul 6 (`lab6-task-patterns`), `docs/freertos_concepts.md`
- [FreeRTOS: `xTaskDelayUntil`](https://www.freertos.org/Documentation/02-Kernel/04-API-references/02-Task-control/03-xTaskDelayUntil), [cozi](https://www.freertos.org/Documentation/02-Kernel/02-Kernel-features/02-Queues-mutexes-and-semaphores/01-Queues)
- [Arduino-ESP32: GPIO și întreruperi](https://docs.espressif.com/projects/arduino-esp32/en/latest/api/gpio.html)


//////////READ ME PERSONAL
# Tema 04 – Tracker personal de autobuz pe ESP32-C3

Utilizatorul alege într-o aplicație Java **linia**, **sensul** și **stația**. Placa ESP32-C3
îi arată pe LED cât de aproape este autobuzul și când trebuie să plece spre stație. Când
urcă în autobuz, apasă **BOOT**, iar confirmarea ajunge la aplicație.

## Arhitectura

```mermaid
flowchart LR
    CTP["CTP Cluj live<br/>(serverul cursului)"]
    R((RabbitMQ<br/>cluj.vehicles))
    subgraph APP["Aplicația Java"]
        API[ApiClient<br/>linii, trasee, stații]
        FEED[VehicleFeed<br/>ultima poziție/vehicul]
        TR[Tracker<br/>cel mai apropiat autobuz]
        LINK[BoardLink<br/>MQTT]
    end
    B((Broker MQTT<br/>:11188))
    subgraph ESP["ESP32-C3 (FreeRTOS)"]
        CMD[task comenzi<br/>aperiodic]
        ST[(starea<br/>mutex)]
        LED[task LED<br/>T = 50 ms]
        HB[task heartbeat<br/>T = 5 s]
        BTN[task buton<br/>sporadic]
        ISR[ISR BOOT]
    end
    CTP -- REST --> API
    CTP --> R --> FEED
    API --> TR
    FEED --> TR --> LINK
    LINK -- "commands: CFG / BUS / NONE" --> B --> CMD
    CMD --> ST
    ST --> LED
    ST --> HB
    ISR --> BTN --> ST
    HB -- "events: ALIVE" --> B
    BTN -- "events: CONFIRM" --> B
    B --> LINK
```

**Împărțirea muncii.** Aplicația face calculele grele: alege autobuzul și estimează
distanța și timpul. Placa decide **ce înseamnă** timpul pentru utilizator (când să plece),
pentru că ea cunoaște timpul de mers și are LED-ul.

### Cum alege aplicația autobuzul

1. Din `/api/line?route_id=N` ia traseul (`shape`) și stațiile sensului ales. Datele se
   citesc o singură dată.
2. Din RabbitMQ (`cluj.vehicles`, coadă temporară proprie) păstrează ultima poziție a
   fiecărui vehicul.
3. La fiecare 5 s, pentru fiecare vehicul care trece de filtre, calculează poziția lui pe
   traseu (metri de la început, prin cel mai apropiat punct al traseului) și o compară cu
   poziția stației. Filtre: același `trip_id` ca sensul ales, poziție mai nouă de 120 s,
   cel mult 150 m de traseu, încă neajuns la stație (o toleranță de 50 m după stație).
4. Alege vehiculul cu cea mai mică distanță până la stație. Timpul estimat este
   distanța împărțită la o viteză medie presupusă de 5 m/s (18 km/h), configurabilă cu
   `AVG_SPEED_MS`.

Limitări cunoscute: vehiculele fără `trip_id` se ignoră (nu se știe încotro merg); pe
liniile circulare, stația și vehiculul pot fi proiectate pe același punct al traseului;
viteza reală nu se folosește (unitatea ei nu e documentată), deci estimarea e orientativă.

## Mesajele MQTT

Topic-uri: `ssatr/<STUDENT>/devices/<DEVICE_ID>/<kind>`. Plăcile din temele anterioare
primesc comenzi pe `commands`, deci și aici aplicația scrie acolo; placa scrie pe `events`.
Comenzile au cel mult 63 de caractere (limita din `connection.cpp`).

| Topic | Direcție | Mesaj | Când |
|-------|----------|-------|------|
| `commands` | aplicație → placă | `CFG;<mers_s>` | la începutul urmăririi (cu *retain*) |
| `commands` | aplicație → placă | `BUS;<dist_m>;<eta_s>` | la fiecare 5 s, dacă există un autobuz |
| `commands` | aplicație → placă | `NONE` | la fiecare 5 s, dacă nu există |
| `events` | placă → aplicație | `<id>;<timestamp>;ALIVE;<mod>;<eta_rămas_s>` | la fiecare 5 s |
| `events` | placă → aplicație | `<id>;<timestamp>;CONFIRM` | la apăsarea BOOT |

Aplicația află ID-ul plăcii din topic-ul primului mesaj `ALIVE` (sau din variabila
`DEVICE_ID`).

## Taskurile de pe placă

| Task | Tip | Perioadă / eliberare | Prioritate | Ce face |
|------|-----|----------------------|------------|---------|
| `led_task` | periodic | 50 ms | 5 | calculează modul din stare și comandă LED-ul |
| `button_task` | sporadic | apăsare BOOT, interval minim 1000 ms | 4 | respinge apăsările prea dese, marchează „urcat”, trimite `CONFIRM` |
| `command_task` | aperiodic | sosirea unei comenzi | 3 | interpretează `CFG`/`BUS`/`NONE` și actualizează starea |
| `heartbeat_task` | periodic | 5000 ms | 2 | trimite `ALIVE` cu modul curent |
| ISR BOOT | întrerupere | front descrescător | – | pune apăsarea în coada butonului |

De ce așa:

- **LED-ul are task periodic separat** (50 ms), pentru că tiparele de clipire cer o grilă
  de timp regulată, indiferent când sosesc mesajele. Cea mai mică perioadă are cea mai mare
  prioritate (Rate Monotonic).
- **Comenzile sunt aperiodice**: sosesc când vrea aplicația. `command_received()` rulează
  pe taskul clientului MQTT, deci doar copiază textul în coadă; interpretarea se face în
  `command_task`.
- **Butonul este sporadic**: apăsările sunt rare, dar contactele produc și întreruperi
  multiple (bounce). Intervalul minim de 1000 ms între apăsările acceptate le filtrează.
  Momentul apăsării este pus în coadă de ISR, nu citit de task.
- **Heartbeat-ul** are cea mai mică prioritate: nu are termen strâns. Îi permite aplicației
  să afle ID-ul plăcii și să observe dacă placa a căzut.
- **Starea** (`TrackerState`) este partajată de patru taskuri și protejată de un mutex,
  ținut doar cât se copiază sau se scrie câmpurile. Fără `Serial` sau `mqtt_publish()` cât
  timp e luat.
- Timpul rămas până la autobuz se calculează pe placă: `eta_s` din ultimul `BUS` minus
  secundele scurse de atunci. Așa LED-ul rămâne corect între două mesaje de 5 s.

## LED-ul și butonul

`eta` = timpul rămas până la autobuz; `mers` = timpul de mers până la stație, introdus în
aplicație.

| LED | Condiție | Ce trebuie să faci |
|-----|----------|--------------------|
| clipește lent (1 Hz) | `eta` > `mers` + 180 s | ai timp |
| clipește mediu (2 Hz) | `mers` < `eta` ≤ `mers` + 180 s | pregătește-te |
| clipește rapid (5 Hz) | `eta` ≤ `mers` | **pleacă acum spre stație** |
| aprins continuu | `eta` ≤ 20 s | autobuzul e la stație |
| un puls scurt la 3 s | aplicația nu găsește niciun autobuz care se apropie | – |
| două pulsuri scurte la 3 s | aplicația nu a mai trimis nimic de 30 s | verifică aplicația |
| 5 clipiri rapide, apoi stins | ai apăsat BOOT | ai confirmat că ai urcat |

**BOOT** înseamnă „am urcat în autobuz”: placa trimite `CONFIRM`, aplicația o afișează și
oprește urmărirea. O urmărire nouă se pornește repornind aplicația.

## Cum se rulează

### 1. Setări (nu se urcă pe GitHub)

Cheia API și contul RabbitMQ se primesc la laborator și se dau prin **variabile de mediu**.
În PowerShell, în terminalul din care porniți aplicația:

```powershell
$env:STUDENT = "popescu-ion"
$env:CHEIE_API = "<cheia primită>"
$env:RABBIT_USER = "<utilizator>"
$env:RABBIT_PASS = "<parolă>"
```

Opționale: `URL_APLICATIE` (implicit `https://control.aut.utcluj.ro/publictransport`),
`RABBIT_HOST` (`control.aut.utcluj.ro`), `RABBIT_PORT` (`11156`), `RABBIT_VHOST` (`/`),
`MQTT_URI` (`tcp://control.aut.utcluj.ro:11188`), `DEVICE_ID`, `AVG_SPEED_MS`.

### 2. Placa

1. În `esp32_tracker/config.h` puneți `STUDENT` (identic cu variabila de mediu) și, acasă,
   rețeaua voastră Wi-Fi (doar 2.4 GHz). Înainte de commit, puneți înapoi `iot-demo`.
2. Arduino IDE: deschideți `esp32_tracker/esp32_tracker.ino`; placa `ESP32C3 Dev Module`,
   `USB CDC On Boot: Enabled`; Upload; Serial Monitor la 115200 baud.

### 3. Aplicația

```powershell
cd aplicatie-java
mvn -q compile exec:java
```

Alegeți linia, sensul, stația și timpul de mers. Apoi aplicația așteaptă placa, trimite
`CFG` și afișează la fiecare 5 s autobuzul urmărit. Fluxul RabbitMQ nu păstrează istoric:
flota se adună în aproximativ un minut, până atunci apare „niciun autobuz”.

### 4. Verificare

- Aplicația scrie `Placă: esp32-xxxxxx`, apoi o linie la 5 s cu distanța și timpul.
- LED-ul își schimbă tiparul pe măsură ce autobuzul se apropie.
- Apăsați BOOT: pe placă 5 clipiri, în aplicație mesajul de confirmare.