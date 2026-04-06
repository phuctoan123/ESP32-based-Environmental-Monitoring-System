# ESP32-based Environmental Monitoring System

An end-to-end IoT monitoring project:

- **ESP32 (FreeRTOS)** reads **DHT20** temperature/humidity + light sensor, drives a **buzzer alarm**, and broadcasts sensor JSON via **WebSocket**.
- **Android dashboard app (Java, MVVM)** connects to ESP32, shows **cards + real-time chart**, **logs CSV**, **exports to Excel**, supports **IP change UI**, **pull-to-refresh reload**, **OSM map (phone location)**, and **fire alert notification + vibration** when buzzer turns ON.
- **On-device “AI forecast” (+1 minute)** runs on Android using a lightweight model file generated from your exported XLSX.

---

## Demo Features

- Live metrics: Temperature, Humidity, DeltaTemp, Alarm status, Environment (Bright/Dark)
- Real-time line chart: Temperature + Humidity
- WebSocket live stream from ESP32 (no cloud required)
- Change ESP32 IP from UI + reconnect
- Pull down to reload/reconnect
- CSV logging + Export to **.xlsx**
- Map (OpenStreetMap / OSMDroid) using **phone location** (one-shot)
- Fire alert: notification + vibration when `buzzerState` switches **OFF → ON**
- AI forecast (+1 minute): temperature + humidity prediction

---

## Architecture (High Level)

```mermaid
flowchart LR
  ESP32["ESP32 (FreeRTOS)\nDHT20 + Light + Buzzer"] -->|WebSocket JSON| APP["Android App (Java)\nDashboard + Charts"]
  APP -->|CSV log| CSV["sensor_log.csv (internal)"]
  APP -->|Export| XLSX["Excel .xlsx (user-selected location)"]
  APP -->|AI forecast| MODEL["forecast_model.json (assets)"]
```

---

## Data Format (WebSocket JSON)

ESP32 broadcasts JSON frames like:

```json
{
  "temperature": 30.4,
  "humidity": 56.0,
  "deltaTemp": 0.7,
  "buzzerState": 1,
  "light": "SANG"
}
```

Notes:
- `buzzerState`: `0` = OFF, `1` = ON
- `light`: `"SANG"` / `"TOI"` from ESP32, Android displays **Bright/Dark**
- If ESP32 sends humidity as `0.56` (ratio), Android normalizes to `%` automatically.

---

## Android App (Build & Run)

### Requirements
- Android Studio **Hedgehog or newer**
- A real Android device recommended (WebSocket + local network)

### Run
1. Open the project in Android Studio.
2. Connect your phone (USB debugging enabled).
3. Run the app.

### Set ESP32 IP
In the dashboard toolbar menu:
- **Set ESP32 IP** → enter IP (e.g. `192.168.1.9`) → Save

The app reconnects automatically. The current WS URL is shown on the dashboard.

### Pull to Refresh
Swipe down on the dashboard to reconnect/reload the stream.

---

## ESP32 Firmware (FreeRTOS + WebSocket)

This repo includes a FreeRTOS-based WebSocket sketch:

- `esp32/esp32_ws_freertos.ino`

You can also use your own sketch as long as it broadcasts the JSON fields above to:
- `ws://<ESP32_IP>:81/`

---

## CSV Logging + Excel Export

- The app writes a CSV log continuously (internal app storage).
- Tap **Export to Excel** → choose a location → the app writes an `.xlsx`.

CSV header:

`timestampMs,deviceIp,temperature,humidity,deltaTemp,buzzerState,light`

---

## Map (OSMDroid)

- Map is displayed **below the chart**.
- The marker shows **phone location** (one-shot) and includes `lat/lng` diagnostics in marker description.

Permissions:
- Location permission is requested at runtime.

---

## Fire Alert (Notification + Vibration)

When `buzzerState` transitions **0 → 1**, the app:
- Vibrates the phone
- Posts a high-priority notification: **“Fire Alert”**

Android 13+:
- The app requests `POST_NOTIFICATIONS`.

---

## AI Forecast (+1 minute)

The Android app loads an on-device model from:

- `app/src/main/assets/forecast_model.json`

### Train / Update the model from your XLSX

Use the PowerShell training script:

```powershell
cd C:\path\to\ESP32-based-Environmental-Monitoring-System
powershell -ExecutionPolicy Bypass -File tools\train_forecast_model.ps1 `
  -XlsxPath data\esp32_sensor_log.xlsx `
  -OutJsonPath app\src\main\assets\forecast_model.json
```

Assumptions:
- ESP32 sample period = **2 seconds**
- Forecast horizon = **60 seconds** (30 steps)

After training:
1. Rebuild/reinstall the Android app.
2. The dashboard will show **Forecast Temp (+1m)** and **Forecast Humidity (+1m)**.

---

## Repository Notes / What to Commit

This repo ignores generated data/build artifacts:
- `build/`, `app/build/`, `.gradle*`, `.idea/`, `data/*.xlsx`

---

## Troubleshooting

- **No data / cannot connect**:
  - Ensure phone and ESP32 are on the same network
  - Confirm WebSocket URL: `ws://<ip>:81/`
  - Use pull-to-refresh or re-set the IP
- **Map shows wrong location**:
  - Turn on Location Services on the phone
  - Grant Location permission to the app
- **No notifications on Android 13+**:
  - Allow notification permission in system settings

---

## License

Choose a license (MIT/Apache-2.0) before sharing publicly, if desired.
