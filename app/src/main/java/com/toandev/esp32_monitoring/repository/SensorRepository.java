package com.toandev.esp32_monitoring.repository;

import androidx.annotation.Nullable;

import com.toandev.esp32_monitoring.BuildConfig;
import com.toandev.esp32_monitoring.model.SensorData;
import com.toandev.esp32_monitoring.network.ApiService;
import com.toandev.esp32_monitoring.network.RetrofitProvider;
import com.toandev.esp32_monitoring.network.WebSocketSensorClient;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import okhttp3.WebSocket;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SensorRepository {
    public interface Listener {
        void onSensorData(SensorData data);

        void onError(Throwable t);
    }

    private final WebSocketSensorClient webSocketClient;
    private final ApiService apiService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    @Nullable private WebSocket webSocket;
    @Nullable private ScheduledFuture<?> scheduledTask;

    public SensorRepository() {
        this(new WebSocketSensorClient(), RetrofitProvider.createApiService("http://192.168.4.1/"));
    }

    public SensorRepository(WebSocketSensorClient webSocketClient, ApiService apiService) {
        this.webSocketClient = webSocketClient;
        this.apiService = apiService;
    }

    /**
     * Preferred: WebSocket stream.
     * Alternative: HTTP polling.
     * Default behavior: fake stream so the app runs without an ESP32.
     */
    public void start(String wsUrl, Listener listener) {
        stop();

        if (BuildConfig.USE_FAKE_DATA) {
            scheduledTask = FakeSensorDataGenerator.start(scheduler, 1500L, listener::onSensorData);
            return;
        }

        webSocket = webSocketClient.connect(wsUrl, new WebSocketSensorClient.Listener() {
            @Override
            public void onSensorData(SensorData data) {
                listener.onSensorData(data);
            }

            @Override
            public void onError(Throwable t) {
                listener.onError(t);
            }
        });
    }

    public void startHttpPolling(long pollMs, Listener listener) {
        stop();
        scheduledTask = scheduler.scheduleAtFixedRate(() -> {
            Call<SensorData> call = apiService.getSensorData();
            call.enqueue(new Callback<SensorData>() {
                @Override
                public void onResponse(Call<SensorData> call, Response<SensorData> response) {
                    SensorData data = response.body();
                    if (data != null) listener.onSensorData(data);
                }

                @Override
                public void onFailure(Call<SensorData> call, Throwable t) {
                    listener.onError(t);
                }
            });
        }, 0L, pollMs, TimeUnit.MILLISECONDS);
    }

    public void stop() {
        if (webSocket != null) {
            webSocket.close(1000, "Closing");
            webSocket = null;
        }
        if (scheduledTask != null) {
            scheduledTask.cancel(true);
            scheduledTask = null;
        }
    }
}
