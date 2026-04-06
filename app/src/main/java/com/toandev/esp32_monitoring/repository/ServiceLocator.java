package com.toandev.esp32_monitoring.repository;

public final class ServiceLocator {
    private ServiceLocator() {}

    private static volatile SensorRepository sensorRepository;

    public static SensorRepository getSensorRepository() {
        if (sensorRepository == null) {
            synchronized (ServiceLocator.class) {
                if (sensorRepository == null) sensorRepository = new SensorRepository();
            }
        }
        return sensorRepository;
    }
}

