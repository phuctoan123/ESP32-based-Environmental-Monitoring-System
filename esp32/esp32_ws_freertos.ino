#include <WiFi.h>
#include <WebSocketsServer.h>
#include <Wire.h>
#include "DFRobot_DHT20.h"
#include <ArduinoJson.h>

// ================= WIFI =================
// TODO: set your Wi-Fi credentials
const char* ssid = "YOUR_WIFI_SSID";
const char* password = "YOUR_WIFI_PASSWORD";

// ================= WEBSOCKET SERVER =================
// Android app connects to: ws://<ESP32_IP>:81/
WebSocketsServer webSocket(81);

// ================= SENSOR =================
DFRobot_DHT20 dht20;

#define SDA_PIN 21
#define SCL_PIN 22
#define LIGHT_PIN 34
#define BUZZER_PIN 15

// ================= FILTER / ALERT =================
static constexpr int kNumReadings = 5;
static float tempReadings[kNumReadings];
static int readIndex = 0;
static float totalTemp = 0;
static bool bufferFull = false;

static float prevTemp = 0;
static constexpr float TEMP_DELTA = 0.5f;
static constexpr int LIGHT_THRESHOLD = 2000;

// ================= FreeRTOS =================
static constexpr uint32_t SENSOR_PERIOD_MS = 2000;
static constexpr uint32_t BUZZER_PULSE_MS = 200;

struct SensorPacket {
  uint32_t timestampMs;
  float temperature;
  float humidity;
  float deltaTemp;
  int buzzerState;
  int light;
};

static QueueHandle_t gSensorQueue = nullptr;

static void setup_wifi() {
  Serial.begin(115200);
  Serial.print("Connecting WiFi...");

  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }

  Serial.println("\n✅ WiFi connected");
  Serial.print("IP ESP32: ");
  Serial.println(WiFi.localIP());
}

static void webSocketEvent(uint8_t num, WStype_t type, uint8_t* payload, size_t length) {
  switch (type) {
    case WStype_CONNECTED: {
      IPAddress ip = webSocket.remoteIP(num);
      Serial.printf("✅ WS client connected: id=%u ip=%s\n", num, ip.toString().c_str());
      break;
    }
    case WStype_DISCONNECTED:
      Serial.printf("❌ WS client disconnected: id=%u\n", num);
      break;
    case WStype_TEXT:
      Serial.printf("📩 WS recv from %u: %s\n", num, (char*)payload);
      break;
    default:
      break;
  }
}

static void sensorTask(void* pv) {
  (void)pv;
  TickType_t lastWake = xTaskGetTickCount();

  while (true) {
    vTaskDelayUntil(&lastWake, pdMS_TO_TICKS(SENSOR_PERIOD_MS));

    float temp = dht20.getTemperature();
    float hum = dht20.getHumidity();
    int light = analogRead(LIGHT_PIN);

    totalTemp -= tempReadings[readIndex];
    tempReadings[readIndex] = temp;
    totalTemp += temp;

    readIndex++;
    if (readIndex >= kNumReadings) {
      readIndex = 0;
      bufferFull = true;
    }

    float avgTemp = bufferFull ? totalTemp / kNumReadings : totalTemp / (readIndex == 0 ? 1 : readIndex);

    float deltaTemp = avgTemp - prevTemp;
    bool tempAlert = (deltaTemp >= TEMP_DELTA);
    bool lightAlert = (light > LIGHT_THRESHOLD);
    int buzzerState = (tempAlert || lightAlert) ? 1 : 0;

    prevTemp = avgTemp;

    if (buzzerState == 1) {
      digitalWrite(BUZZER_PIN, HIGH);
      vTaskDelay(pdMS_TO_TICKS(BUZZER_PULSE_MS));
      digitalWrite(BUZZER_PIN, LOW);
    }

    SensorPacket pkt{};
    pkt.timestampMs = millis();
    pkt.temperature = avgTemp;
    pkt.humidity = hum;
    pkt.deltaTemp = deltaTemp;
    pkt.buzzerState = buzzerState;
    pkt.light = light;

    xQueueOverwrite(gSensorQueue, &pkt);
  }
}

static void wsTask(void* pv) {
  (void)pv;

  StaticJsonDocument<256> doc;
  String json;

  while (true) {
    webSocket.loop();
    webSocket.cleanupClients();

    SensorPacket pkt{};
    if (xQueueReceive(gSensorQueue, &pkt, 0) == pdTRUE) {
      doc.clear();
      doc["temperature"] = pkt.temperature;
      doc["humidity"] = pkt.humidity;
      doc["deltaTemp"] = pkt.deltaTemp;
      doc["buzzerState"] = pkt.buzzerState;
      doc["light"] = (pkt.light > LIGHT_THRESHOLD) ? "SANG" : "TOI";
      serializeJson(doc, json);

      webSocket.broadcastTXT(json);
      Serial.println("📤 Sent WS: " + json);
    }

    vTaskDelay(pdMS_TO_TICKS(10));
  }
}

void setup() {
  setup_wifi();

  Wire.begin(SDA_PIN, SCL_PIN);

  pinMode(LIGHT_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);

  while (dht20.begin() != 0) {
    Serial.println("❌ DHT20 not found!");
    delay(1000);
  }
  Serial.println("✅ DHT20 ready");

  for (int i = 0; i < kNumReadings; i++) tempReadings[i] = 0;

  webSocket.begin();
  webSocket.onEvent(webSocketEvent);
  Serial.println("✅ WebSocket server started");
  Serial.println("WS URL: ws://<ESP32_IP>:81/");

  gSensorQueue = xQueueCreate(1, sizeof(SensorPacket));

  xTaskCreatePinnedToCore(wsTask, "wsTask", 8192, nullptr, 2, nullptr, 0);
  xTaskCreatePinnedToCore(sensorTask, "sensorTask", 4096, nullptr, 1, nullptr, 1);
}

void loop() {
  vTaskDelay(pdMS_TO_TICKS(1000));
}

