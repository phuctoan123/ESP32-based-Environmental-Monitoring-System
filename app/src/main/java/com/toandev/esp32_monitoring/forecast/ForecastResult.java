package com.toandev.esp32_monitoring.forecast;

public class ForecastResult {
    public final double predictedTempC;
    public final double predictedHumidityPercent;

    public ForecastResult(double predictedTempC, double predictedHumidityPercent) {
        this.predictedTempC = predictedTempC;
        this.predictedHumidityPercent = predictedHumidityPercent;
    }
}

