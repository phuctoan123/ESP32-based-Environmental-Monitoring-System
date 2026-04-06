# ESP32 Firmware (FreeRTOS + WebSocket)

This folder contains a reference Arduino sketch using ESP32's FreeRTOS to:

- Read DHT20 temperature/humidity
- Read a light sensor (ADC)
- Drive a buzzer pulse when an alert condition occurs
- Broadcast JSON frames via WebSocket at `ws://<ESP32_IP>:81/`

File:
- `esp32_ws_freertos.ino`

Expected JSON fields (Android app compatible):

```json
{"temperature":30.4,"humidity":56.0,"deltaTemp":0.7,"buzzerState":1,"light":"SANG"}
```

