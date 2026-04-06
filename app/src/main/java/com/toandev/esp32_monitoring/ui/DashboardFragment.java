package com.toandev.esp32_monitoring.ui;

import android.animation.ObjectAnimator;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.toandev.esp32_monitoring.R;
import com.toandev.esp32_monitoring.databinding.FragmentDashboardBinding;
import com.toandev.esp32_monitoring.model.SensorData;
import com.toandev.esp32_monitoring.notify.AlarmNotifier;
import com.toandev.esp32_monitoring.notify.VibrationHelper;
import com.toandev.esp32_monitoring.repository.ServiceLocator;
import com.toandev.esp32_monitoring.viewmodel.SensorUiState;
import com.toandev.esp32_monitoring.viewmodel.SensorViewModel;
import com.toandev.esp32_monitoring.export.XlsxExporter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DashboardFragment extends Fragment {
    private FragmentDashboardBinding binding;
    private SensorViewModel viewModel;
    private ObjectAnimator alarmPulseAnimator;
    private final ExecutorService exportExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> requestPostNotifications =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // no-op
            });

    private final ActivityResultLauncher<String> createXlsxLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            ), this::onXlsxUriSelected);

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        binding.toolbar.setTitle(getString(R.string.app_title_dashboard));
        maybeRequestNotificationPermission();

        SensorViewModel.Factory factory = new SensorViewModel.Factory(
                requireActivity().getApplication(),
                ServiceLocator.getSensorRepository()
        );
        viewModel = new ViewModelProvider(this, factory).get(SensorViewModel.class);

        setupChart();

        binding.btnExportXlsx.setOnClickListener(v -> {
            String suggestedName = "esp32_sensor_log.xlsx";
            createXlsxLauncher.launch(suggestedName);
        });

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.refresh());

        binding.toolbar.inflateMenu(R.menu.menu_dashboard);
        binding.toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_set_ip) {
                showSetIpDialog();
                return true;
            }
            return false;
        });

        viewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state == null) return;
            SensorData latest = state.getLatest();

            binding.valueTemp.setText(latest != null
                    ? String.format(Locale.US, "%.1f°C", latest.getTemperatureC())
                    : "--");
            binding.valueHumidity.setText(latest != null
                    ? String.format(Locale.US, "%.1f%%", latest.getHumidityPercent())
                    : "--");
            binding.valueDelta.setText(latest != null
                    ? String.format(Locale.US, "%+.1f°C", latest.getDeltaTempC())
                    : "--");
            binding.valueAlarm.setText(latest != null
                    ? (latest.getBuzzerState() == 1 ? getString(R.string.alarm_on) : getString(R.string.alarm_off))
                    : "--");

            binding.valueLight.setText(latest != null && latest.getLight() != null
                    ? (isBright(latest.getLight()) ? getString(R.string.light_bright) : getString(R.string.light_dark))
                    : "--");

            boolean isAlarm = latest != null && latest.getBuzzerState() == 1;
            renderAlarm(isAlarm);
            updateChart(state.getTempHistory(), state.getHumidityHistory());

            binding.valueForecastTemp.setText(state.getForecastTemp1m() != null
                    ? String.format(Locale.US, "%.1f°C", state.getForecastTemp1m())
                    : "--");
            binding.valueForecastHumidity.setText(state.getForecastHumidity1m() != null
                    ? String.format(Locale.US, "%.1f%%", state.getForecastHumidity1m())
                    : "--");

            if (state.isFireAlarm()) {
                VibrationHelper.vibrateAlarm(requireContext());
                AlarmNotifier.notifyFireAlarm(requireContext());
            }

            binding.deviceAddress.setText(getString(R.string.label_device) + ": " + state.getDeviceAddress());
            binding.swipeRefresh.setRefreshing(false);
        });
    }

    private void maybeRequestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPostNotifications.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void onXlsxUriSelected(@Nullable Uri uri) {
        if (uri == null) return;

        Toast.makeText(requireContext(), getString(R.string.export_in_progress), Toast.LENGTH_SHORT).show();
        exportExecutor.execute(() -> {
            try {
                XlsxExporter.exportCsvToXlsx(
                        requireContext(),
                        viewModel.getCsvLogFile(),
                        uri
                );
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), getString(R.string.export_done), Toast.LENGTH_SHORT).show()
                );
            } catch (Throwable t) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "Export failed: " + t.getMessage(), Toast.LENGTH_LONG).show()
                );
            }
        });
    }

    private void showSetIpDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_set_ip, null, false);
        EditText edit = dialogView.findViewById(R.id.edit_ip);
        edit.setText(extractIpForDisplay(viewModel.getWsUrl()));

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.title_set_device_ip)
                .setView(dialogView)
                .setNegativeButton(R.string.action_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String ip = edit.getText() != null ? edit.getText().toString() : "";
                    viewModel.setDeviceIp(ip);
                })
                .show();
    }

    private static String extractIpForDisplay(String wsUrl) {
        if (wsUrl == null) return "";
        try {
            android.net.Uri uri = android.net.Uri.parse(wsUrl);
            String host = uri.getHost();
            return host != null ? host : "";
        } catch (Throwable t) {
            return "";
        }
    }

    private void setupChart() {
        binding.lineChart.getDescription().setEnabled(false);
        binding.lineChart.setTouchEnabled(true);
        binding.lineChart.setPinchZoom(true);
        binding.lineChart.getAxisRight().setEnabled(false);
        binding.lineChart.getXAxis().setEnabled(false);

        int axisColor = ContextCompat.getColor(requireContext(), R.color.chart_axis);
        binding.lineChart.getAxisLeft().setTextColor(axisColor);
        Legend legend = binding.lineChart.getLegend();
        legend.setTextColor(axisColor);
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.TOP);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.RIGHT);
    }

    private void updateChart(List<Float> tempHistory, List<Float> humidityHistory) {
        List<Entry> tempEntries = new ArrayList<>();
        for (int i = 0; i < tempHistory.size(); i++) tempEntries.add(new Entry(i, tempHistory.get(i)));

        List<Entry> humidityEntries = new ArrayList<>();
        for (int i = 0; i < humidityHistory.size(); i++) humidityEntries.add(new Entry(i, humidityHistory.get(i)));

        int tempColor = ContextCompat.getColor(requireContext(), R.color.temp_line);
        int humidityColor = ContextCompat.getColor(requireContext(), R.color.humidity_line);

        LineDataSet tempSet = new LineDataSet(tempEntries, getString(R.string.series_temperature));
        tempSet.setColor(tempColor);
        tempSet.setDrawCircles(false);
        tempSet.setLineWidth(2f);
        tempSet.setDrawValues(false);
        tempSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        LineDataSet humiditySet = new LineDataSet(humidityEntries, getString(R.string.series_humidity));
        humiditySet.setColor(humidityColor);
        humiditySet.setDrawCircles(false);
        humiditySet.setLineWidth(2f);
        humiditySet.setDrawValues(false);
        humiditySet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        binding.lineChart.setData(new LineData(tempSet, humiditySet));
        binding.lineChart.invalidate();
    }

    private void renderAlarm(boolean isAlarm) {
        if (isAlarm) {
            binding.alarmCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.alarm_bg));
            binding.alarmTitle.setText(getString(R.string.alarm_title));
            binding.alarmSubtitle.setText(getString(R.string.alarm_subtitle));
            binding.alarmIcon.setColorFilter(ContextCompat.getColor(requireContext(), R.color.alarm_fg));

            if (alarmPulseAnimator == null) {
                alarmPulseAnimator = ObjectAnimator.ofFloat(binding.alarmIcon, View.ALPHA, 1f, 0.2f, 1f);
                alarmPulseAnimator.setDuration(800);
                alarmPulseAnimator.setRepeatCount(ObjectAnimator.INFINITE);
                alarmPulseAnimator.start();
            }
        } else {
            if (alarmPulseAnimator != null) {
                alarmPulseAnimator.cancel();
                alarmPulseAnimator = null;
            }

            binding.alarmCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.ok_bg));
            binding.alarmTitle.setText(getString(R.string.ok_title));
            binding.alarmSubtitle.setText(getString(R.string.ok_subtitle));
            binding.alarmIcon.setColorFilter(ContextCompat.getColor(requireContext(), R.color.ok_fg));
            binding.alarmIcon.setAlpha(1f);
        }
    }

    private static boolean isBright(String lightValue) {
        String v = lightValue.trim();
        return "SANG".equalsIgnoreCase(v) || "BRIGHT".equalsIgnoreCase(v) || "1".equals(v) || "TRUE".equalsIgnoreCase(v);
    }

    @Override
    public void onDestroyView() {
        if (alarmPulseAnimator != null) {
            alarmPulseAnimator.cancel();
            alarmPulseAnimator = null;
        }
        exportExecutor.shutdownNow();
        binding = null;
        super.onDestroyView();
    }
}
