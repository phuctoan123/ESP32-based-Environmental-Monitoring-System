package com.toandev.esp32_monitoring.model;

import com.google.gson.annotations.SerializedName;

public class SensorData {
    @SerializedName("temperature")
    private double temperatureC;

    @SerializedName("humidity")
    private double humidityPercent;

    @SerializedName("deltaTemp")
    private double deltaTempC;

    @SerializedName("buzzerState")
    private int buzzerState;

    @SerializedName("light")
    private String light;

    public SensorData(double temperatureC, double humidityPercent, double deltaTempC, int buzzerState, String light) {
        this.temperatureC = temperatureC;
        this.humidityPercent = humidityPercent;
        this.deltaTempC = deltaTempC;
        this.buzzerState = buzzerState;
        this.light = light;
    }

    public double getTemperatureC() {
        return temperatureC;
    }

    public double getHumidityPercent() {
        // ESP32 may send humidity as a ratio (0.0–1.0). Normalize to percent for UI/logging.
        if (humidityPercent >= 0.0 && humidityPercent <= 1.0) {
            return humidityPercent * 100.0;
        }
        return humidityPercent;
    }

    public double getDeltaTempC() {
        return deltaTempC;
    }

    public int getBuzzerState() {
        return buzzerState;
    }

    public String getLight() {
        return light;
    }
}
