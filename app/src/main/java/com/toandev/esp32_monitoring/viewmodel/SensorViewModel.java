package com.toandev.esp32_monitoring.viewmodel;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.toandev.esp32_monitoring.BuildConfig;
import com.toandev.esp32_monitoring.forecast.ForecastModel;
import com.toandev.esp32_monitoring.forecast.ForecastResult;
import com.toandev.esp32_monitoring.model.SensorData;
import com.toandev.esp32_monitoring.export.CsvSensorLogger;
import com.toandev.esp32_monitoring.prefs.AppPrefs;
import com.toandev.esp32_monitoring.repository.SensorRepository;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class SensorViewModel extends ViewModel {
    private final SensorRepository repository;
    private final MutableLiveData<SensorUiState> uiState = new MutableLiveData<>(SensorUiState.empty());
    private final int maxPoints = 60;
    private final CsvSensorLogger csvLogger;
    private final Application application;
    private volatile String wsUrl;
    private final ForecastModel forecastModel;
    private volatile int lastBuzzerState = 0;

    private SensorViewModel(@NonNull Application application, SensorRepository repository) {
        this.repository = repository;
        this.application = application;
        this.csvLogger = new CsvSensorLogger(application, "sensor_log.csv");
        this.wsUrl = AppPrefs.getWsUrl(application, BuildConfig.WS_URL);
        this.forecastModel = ForecastModel.tryLoad(application);

        startStream();
    }

    private void startStream() {
        final String url = wsUrl;
        repository.start(url, new SensorRepository.Listener() {
            @Override
            public void onSensorData(SensorData data) {
                csvLogger.log(data, extractHost(url));

                SensorUiState prev = uiState.getValue();
                List<Float> prevTemps = prev != null ? prev.getTempHistory() : new ArrayList<>();
                List<Float> prevHumids = prev != null ? prev.getHumidityHistory() : new ArrayList<>();

                List<Float> newTemps = appendCapped(prevTemps, (float) data.getTemperatureC(), maxPoints);
                List<Float> newHumids = appendCapped(prevHumids, (float) data.getHumidityPercent(), maxPoints);

                Double fTemp = null;
                Double fHum = null;
                if (forecastModel != null) {
                    ForecastResult r = forecastModel.predict1m(data);
                    fTemp = r.predictedTempC;
                    fHum = r.predictedHumidityPercent;
                }

                boolean fireAlarmEdge = lastBuzzerState != 1 && data.getBuzzerState() == 1;
                lastBuzzerState = data.getBuzzerState();

                uiState.postValue(new SensorUiState(data, newTemps, newHumids, fTemp, fHum, url, fireAlarmEdge));
            }

            @Override
            public void onError(Throwable t) {
                // Could expose an error LiveData if needed.
            }
        });
    }

    public LiveData<SensorUiState> getUiState() {
        return uiState;
    }

    public File getCsvLogFile() {
        return csvLogger.getCsvFile();
    }

    public String getWsUrl() {
        return wsUrl;
    }

    public void setDeviceIp(@NonNull String ip) {
        String trimmed = ip.trim();
        if (trimmed.isEmpty()) return;
        String newUrl = "ws://" + trimmed + ":81/";
        setWsUrl(newUrl);
    }

    public void setWsUrl(@NonNull String newWsUrl) {
        String trimmed = newWsUrl.trim();
        if (trimmed.isEmpty()) return;
        this.wsUrl = trimmed;
        AppPrefs.setWsUrl(application, trimmed);
        startStream();
    }

    public void refresh() {
        startStream();
    }

    @Override
    protected void onCleared() {
        repository.stop();
        if (csvLogger != null) csvLogger.shutdown();
        super.onCleared();
    }

    private static List<Float> appendCapped(List<Float> src, float value, int max) {
        ArrayList<Float> out = new ArrayList<>(src.size() + 1);
        out.addAll(src);
        out.add(value);
        int start = Math.max(0, out.size() - max);
        if (start > 0) return new ArrayList<>(out.subList(start, out.size()));
        return out;
    }

    public static class Factory implements ViewModelProvider.Factory {
        private final Application application;
        private final SensorRepository repository;

        public Factory(@NonNull Application application, SensorRepository repository) {
            this.application = application;
            this.repository = repository;
        }

        @NonNull
        @Override
        @SuppressWarnings("unchecked")
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            return (T) new SensorViewModel(application, repository);
        }
    }

    private static String extractHost(String wsUrl) {
        try {
            Uri uri = Uri.parse(wsUrl);
            String host = uri.getHost();
            return host != null ? host : "unknown";
        } catch (Throwable t) {
            return "unknown";
        }
    }
}
