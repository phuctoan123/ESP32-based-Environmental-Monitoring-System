package com.toandev.esp32_monitoring.repository;

import com.toandev.esp32_monitoring.model.SensorData;

import java.util.Random;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class FakeSensorDataGenerator {
    public interface Listener {
        void onSensorData(SensorData data);
    }

    private FakeSensorDataGenerator() {}

    public static ScheduledFuture<?> start(
            ScheduledExecutorService scheduler,
            long periodMs,
            Listener listener
    ) {
        Random random = new Random();

        final double[] temp = new double[]{29.5};
        final double[] humidity = new double[]{63.0};
        final double[] lastTemp = new double[]{temp[0]};

        return scheduler.scheduleAtFixedRate(() -> {
            // Random-walk with occasional spikes to demonstrate alarm behavior.
            double spike = random.nextFloat() < 0.06f ? (1.5 + random.nextDouble() * 1.5) : 0.0;
            temp[0] += (-0.25 + random.nextDouble() * 0.60) + spike;
            humidity[0] += (-0.8 + random.nextDouble() * 1.6);

            humidity[0] = clamp(humidity[0], 35.0, 90.0);
            temp[0] = clamp(temp[0], 18.0, 45.0);

            double delta = temp[0] - lastTemp[0];
            lastTemp[0] = temp[0];

            int buzzerState = Math.abs(delta) >= 0.9 ? 1 : 0;

            SensorData data = new SensorData(
                    round1(temp[0]),
                    round1(humidity[0]),
                    round1(delta),
                    buzzerState,
                    random.nextBoolean() ? "SANG" : "TOI"
            );
            listener.onSensorData(data);
        }, 0L, periodMs, TimeUnit.MILLISECONDS);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round1(double value) {
        return ((int) (value * 10.0)) / 10.0;
    }
}
