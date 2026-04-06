package com.toandev.esp32_monitoring.forecast;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.toandev.esp32_monitoring.model.SensorData;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class ForecastModel {
    public static class Weights {
        // Feature order: [1, temp, hum, deltaTemp, lightBright]
        public double[] tempWeights;
        public double[] humWeights;
    }

    private static final String ASSET_NAME = "forecast_model.json";

    private final Weights weights;

    private ForecastModel(Weights weights) {
        this.weights = weights;
    }

    @Nullable
    public static ForecastModel tryLoad(@NonNull Context context) {
        try (InputStreamReader reader = new InputStreamReader(
                context.getAssets().open(ASSET_NAME),
                StandardCharsets.UTF_8
        )) {
            Gson gson = new Gson();
            Weights w = gson.fromJson(reader, Weights.class);
            if (w == null || w.tempWeights == null || w.humWeights == null) return null;
            return new ForecastModel(w);
        } catch (Throwable t) {
            return null;
        }
    }

    public ForecastResult predict1m(@NonNull SensorData latest) {
        double temp = latest.getTemperatureC();
        double hum = latest.getHumidityPercent();
        double deltaTemp = latest.getDeltaTempC();
        double lightBright = isBright(latest.getLight()) ? 1.0 : 0.0;

        double[] x = new double[]{1.0, temp, hum, deltaTemp, lightBright};
        double predTemp = dot(weights.tempWeights, x);
        double predHum = dot(weights.humWeights, x);
        return new ForecastResult(predTemp, predHum);
    }

    private static double dot(double[] w, double[] x) {
        int n = Math.min(w.length, x.length);
        double s = 0.0;
        for (int i = 0; i < n; i++) s += w[i] * x[i];
        return s;
    }

    private static boolean isBright(@Nullable String lightValue) {
        if (lightValue == null) return false;
        String v = lightValue.trim();
        return "SANG".equalsIgnoreCase(v) || "BRIGHT".equalsIgnoreCase(v) || "1".equals(v) || "TRUE".equalsIgnoreCase(v);
    }
}

