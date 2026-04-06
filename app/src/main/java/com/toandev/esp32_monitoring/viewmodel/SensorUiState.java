package com.toandev.esp32_monitoring.viewmodel;

import androidx.annotation.Nullable;
import androidx.annotation.NonNull;

import com.toandev.esp32_monitoring.model.SensorData;

import java.util.Collections;
import java.util.List;

public class SensorUiState {
    @Nullable private final SensorData latest;
    private final List<Float> tempHistory;
    private final List<Float> humidityHistory;
    @Nullable private final Double forecastTemp1m;
    @Nullable private final Double forecastHumidity1m;
    @NonNull private final String deviceAddress;
    private final boolean fireAlarm;

    public SensorUiState(
            @Nullable SensorData latest,
            List<Float> tempHistory,
            List<Float> humidityHistory,
            @Nullable Double forecastTemp1m,
            @Nullable Double forecastHumidity1m,
            @NonNull String deviceAddress,
            boolean fireAlarm
    ) {
        this.latest = latest;
        this.tempHistory = tempHistory == null ? Collections.emptyList() : tempHistory;
        this.humidityHistory = humidityHistory == null ? Collections.emptyList() : humidityHistory;
        this.forecastTemp1m = forecastTemp1m;
        this.forecastHumidity1m = forecastHumidity1m;
        this.deviceAddress = deviceAddress;
        this.fireAlarm = fireAlarm;
    }

    public static SensorUiState empty() {
        return new SensorUiState(null, Collections.emptyList(), Collections.emptyList(), null, null, "--", false);
    }

    @Nullable
    public SensorData getLatest() {
        return latest;
    }

    public List<Float> getTempHistory() {
        return tempHistory;
    }

    public List<Float> getHumidityHistory() {
        return humidityHistory;
    }

    @Nullable
    public Double getForecastTemp1m() {
        return forecastTemp1m;
    }

    @Nullable
    public Double getForecastHumidity1m() {
        return forecastHumidity1m;
    }

    @NonNull
    public String getDeviceAddress() {
        return deviceAddress;
    }

    public boolean isFireAlarm() {
        return fireAlarm;
    }
}
