package com.toandev.esp32_monitoring.network;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.toandev.esp32_monitoring.model.SensorData;

import android.util.Log;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class WebSocketSensorClient {
    private static final String TAG = "WebSocketSensorClient";

    public interface Listener {
        void onSensorData(SensorData data);

        void onError(Throwable t);
    }

    private final OkHttpClient okHttpClient;
    private final Gson gson;

    public WebSocketSensorClient() {
        this(new OkHttpClient(), new Gson());
    }

    public WebSocketSensorClient(OkHttpClient okHttpClient, Gson gson) {
        this.okHttpClient = okHttpClient;
        this.gson = gson;
    }

    public WebSocket connect(String url, Listener listener) {
        Request request = new Request.Builder().url(url).build();
        return okHttpClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket webSocket, Response response) {
                Log.d(TAG, "WebSocket opened: " + url);
            }

            @Override
            public void onMessage(WebSocket webSocket, String text) {
                try {
                    SensorData data = gson.fromJson(text, SensorData.class);
                    if (data != null) listener.onSensorData(data);
                } catch (Throwable t) {
                    // Ignore malformed frames; keep the stream alive.
                }
            }

            @Override
            public void onFailure(WebSocket webSocket, Throwable t, @Nullable Response response) {
                Log.e(TAG, "WebSocket failure: " + url + " response=" + (response != null ? response.code() : "null"), t);
                listener.onError(t);
            }
        });
    }
}
