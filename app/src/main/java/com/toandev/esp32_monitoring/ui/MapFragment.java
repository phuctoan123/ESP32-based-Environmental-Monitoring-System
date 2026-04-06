package com.toandev.esp32_monitoring.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.toandev.esp32_monitoring.databinding.FragmentMapBinding;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Marker;

public class MapFragment extends Fragment {
    private FragmentMapBinding binding;
    private FusedLocationProviderClient fusedClient;
    private Marker youMarker;

    private final ActivityResultLauncher<String> requestFineLocation =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) fetchLocationOnce();
            });

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Configuration.getInstance().setUserAgentValue(requireContext().getPackageName());

        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext());

        binding.map.setTileSource(TileSourceFactory.MAPNIK);
        binding.map.setMultiTouchControls(true);

        GeoPoint defaultPoint = new GeoPoint(0.0, 0.0);
        binding.map.getController().setZoom(2.0);
        binding.map.getController().setCenter(defaultPoint);

        youMarker = new Marker(binding.map);
        youMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        youMarker.setTitle("You");
        youMarker.setPosition(defaultPoint);
        youMarker.setSubDescription("lat=-- lng=--");
        binding.map.getOverlays().add(youMarker);

        ensureLocationAndFetchOnce();
    }

    private void ensureLocationAndFetchOnce() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fetchLocationOnce();
        } else {
            requestFineLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    private void fetchLocationOnce() {
        CancellationTokenSource cts = new CancellationTokenSource();
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                .addOnSuccessListener(location -> {
                    if (binding == null) return;
                    if (location != null) {
                        updateLocation(location.getLatitude(), location.getLongitude(), "current");
                        return;
                    }
                    fusedClient.getLastLocation().addOnSuccessListener(last -> {
                        if (binding == null || last == null) return;
                        updateLocation(last.getLatitude(), last.getLongitude(), "last");
                    });
                });
    }

    private void updateLocation(double lat, double lng, String source) {
        if (binding == null) return;
        GeoPoint p = new GeoPoint(lat, lng);
        youMarker.setPosition(p);
        youMarker.setSubDescription("lat=" + lat + " lng=" + lng + " (" + source + ")");
        binding.map.getController().setZoom(16.0);
        binding.map.getController().animateTo(p);
        binding.map.invalidate();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) binding.map.onResume();
    }

    @Override
    public void onPause() {
        if (binding != null) binding.map.onPause();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
