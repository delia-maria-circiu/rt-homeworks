// Setările semaforului și numele topic-urilor MQTT.
//
// Brokerul este partajat de toți studenții. Înlocuiți STUDENT cu numele vostru
// (fără spații sau diacritice), identic cu Config.STUDENT din dashboard.

#pragma once

#include <Arduino.h>

// Rețeaua Wi-Fi. ESP32-C3 merge doar pe 2.4 GHz. "iot-demo" este rețeaua din
// laborator; acasă puneți aici rețeaua voastră sau hotspot-ul telefonului.
const char* const WIFI_SSID = "locul 1 numai 1";
const char* const WIFI_PASSWORD = "internet505";

const char* const BROKER_URI = "mqtt://control.aut.utcluj.ro:11188";

// serverul de la care placa ia ora exactă (SNTP), pentru timestamp-uri
const char* const NTP_SERVER = "pool.ntp.org";

const char* const STUDENT = "delia-maria-circiu";

// ID-ul device-ului, folosit în topic-uri și în mesaje: "esp32-" urmat de
// ultimele 6 cifre hexa ale adresei MAC a plăcii, de exemplu "esp32-a1b2c3".
// Se citește la pornire (connection.cpp) și se afișează pe Serial.
extern const char* const DEVICE_ID;

// Pinii plăcii ESP32-C3 Super Mini
const int BUTTON_PIN = 9;  // butonul BOOT: LOW cât timp este apăsat (INPUT_PULLUP)
const int LED_PIN = 8;     // LED-ul albastru de pe placă: aprins pe LOW

// Taskurile periodice
const uint32_t LED_PERIOD_MS = 50;          // LED-ul: cea mai mică perioadă => prioritatea cea mai mare
const uint32_t HEARTBEAT_PERIOD_MS = 5000;  // "ALIVE" către aplicație

// Taskul sporadic (butonul): interval minim între două apăsări acceptate
const uint32_t MIN_INTERARRIVAL_MS = 1000;

// Dacă aplicația nu a mai trimis nimic de atât timp, LED-ul arată "fără date"
const uint32_t DATA_TIMEOUT_MS = 30000;

// Cu câte secunde înainte de sosire, autobuzul este considerat "la stație" (LED aprins continuu)
const int32_t ARRIVING_S = 20;
// Cu câte secunde peste timpul de mers începe faza "se apropie"
const int32_t APPROACH_MARGIN_S = 180;

// Scrie în buf topic-ul "ssatr/<STUDENT>/devices/<DEVICE_ID>/<kind>". kind este:
//   "commands"  aplicație -> placă: CFG;<mers_s> | BUS;<dist_m>;<eta_s> | NONE
//   "events"    placă -> aplicație: <id>;<ts>;ALIVE;<mod>;<eta_s> | <id>;<ts>;CONFIRM
inline void make_topic(char* buf, size_t size, const char* kind) {
    snprintf(buf, size, "ssatr/%s/devices/%s/%s", STUDENT, DEVICE_ID, kind);
}
