package com.toandev.esp32_monitoring.network;

import com.toandev.esp32_monitoring.model.SensorData;

import retrofit2.Call;
import retrofit2.http.GET;

public interface ApiService {
    @GET("/sensor")
    Call<SensorData> getSensorData();
}

