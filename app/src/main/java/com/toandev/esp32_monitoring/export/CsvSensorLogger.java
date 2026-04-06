package com.toandev.esp32_monitoring.export;

import android.content.Context;

import androidx.annotation.NonNull;

import com.toandev.esp32_monitoring.model.SensorData;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CsvSensorLogger {
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final File csvFile;

    public CsvSensorLogger(@NonNull Context context, @NonNull String filename) {
        this.csvFile = new File(context.getFilesDir(), filename);
        ensureHeader();
    }

    public File getCsvFile() {
        return csvFile;
    }

    public void log(@NonNull SensorData data, @NonNull String deviceIp) {
        long ts = System.currentTimeMillis();
        String row = String.format(
                Locale.US,
                "%d,%s,%.3f,%.3f,%.3f,%d,%s\n",
                ts,
                escapeCsv(deviceIp),
                data.getTemperatureC(),
                data.getHumidityPercent(),
                data.getDeltaTempC(),
                data.getBuzzerState(),
                escapeCsv(data.getLight() != null ? data.getLight() : "")
        );

        ioExecutor.execute(() -> append(row));
    }

    public void shutdown() {
        ioExecutor.shutdownNow();
    }

    private void ensureHeader() {
        if (csvFile.exists() && csvFile.length() > 0) return;
        append("timestampMs,deviceIp,temperature,humidity,deltaTemp,buzzerState,light\n");
    }

    private void append(String text) {
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(csvFile, true), StandardCharsets.UTF_8)) {
            writer.write(text);
            writer.flush();
        } catch (Throwable ignored) {
            // Best-effort logging; UI should not crash.
        }
    }

    private static String escapeCsv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
