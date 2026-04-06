package com.toandev.esp32_monitoring.notify;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import androidx.annotation.NonNull;

public final class VibrationHelper {
    private VibrationHelper() {}

    public static void vibrateAlarm(@NonNull Context context) {
        long[] pattern = new long[]{0, 250, 150, 250, 150, 400};

        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager vm = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm == null) return;
            Vibrator v = vm.getDefaultVibrator();
            v.vibrate(VibrationEffect.createWaveform(pattern, -1));
            return;
        }

        Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createWaveform(pattern, -1));
        } else {
            //noinspection deprecation
            v.vibrate(pattern, -1);
        }
    }
}

