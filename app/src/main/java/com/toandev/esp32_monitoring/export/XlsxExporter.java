package com.toandev.esp32_monitoring.export;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class XlsxExporter {
    private XlsxExporter() {}

    public static void exportCsvToXlsx(
            @NonNull Context context,
            @NonNull File csvFile,
            @NonNull Uri outputUri
    ) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        try (OutputStream out = resolver.openOutputStream(outputUri);
             Workbook wb = new Workbook(out, "esp32-monitoring", "1.0");
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(context.openFileInput(csvFile.getName()), StandardCharsets.UTF_8)
             )) {
            Worksheet sheet = wb.newWorksheet("SensorData");

            String line;
            int row = 0;
            while ((line = reader.readLine()) != null) {
                String[] cols = splitCsvLine(line);
                for (int col = 0; col < cols.length; col++) {
                    sheet.value(row, col, cols[col]);
                }
                row++;
            }

            wb.finish();
        }
    }

    // Minimal CSV splitting for our generated CSV (no embedded commas except deviceIp quoting).
    private static String[] splitCsvLine(String line) {
        // Fast path: no quotes
        if (!line.contains("\"")) return line.split(",", -1);

        StringBuilder cur = new StringBuilder();
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }
}

