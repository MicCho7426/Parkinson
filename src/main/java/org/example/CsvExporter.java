package org.example;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Serializes sensor snapshots as UTF-8 CSV, including channels discovered at runtime. */
public final class CsvExporter {

    private CsvExporter() {
    }

    /** Writes the supplied snapshots to the target file, replacing its contents if it exists. */
    public static void export(Path filePath, List<SensorSnapshot> snapshots) throws IOException {
        Files.writeString(filePath, toCsv(snapshots), StandardCharsets.UTF_8);
    }

    /** Builds a CSV document with a shared set of columns for every channel in the input. */
    static String toCsv(List<SensorSnapshot> snapshots) {
        List<SensorSnapshot> safeSnapshots = snapshots == null ? List.of() : List.copyOf(snapshots);
        Set<String> dynamicChannels = safeSnapshots.stream()
                .flatMap(snapshot -> snapshot.channelValues().keySet().stream())
                .collect(Collectors.toCollection(TreeSet::new));

        List<String> headers = new ArrayList<>(List.of(
                "timeSeconds",
                "packetCount",
                "sampleRateHz",
                "accelX",
                "accelY",
                "accelZ",
                "accelMagnitude",
                "gyroX",
                "gyroY",
                "gyroZ",
                "gyroMagnitude",
                "batteryPercent",
                "packetReceptionRateCurrent",
                "packetReceptionRateTrial",
                "sensorTimestampMs",
                "availableChannels"));
        dynamicChannels.forEach(channel -> headers.add("channel:" + channel));

        StringBuilder builder = new StringBuilder();
        builder.append(String.join(",", headers)).append(System.lineSeparator());

        for (SensorSnapshot snapshot : safeSnapshots) {
            List<String> row = new ArrayList<>();
            row.add(format(snapshot.timeSeconds()));
            row.add(Long.toString(snapshot.packetCount()));
            row.add(format(snapshot.sampleRateHz()));
            row.add(format(snapshot.accelX()));
            row.add(format(snapshot.accelY()));
            row.add(format(snapshot.accelZ()));
            row.add(format(snapshot.accelMagnitude()));
            row.add(format(snapshot.gyroX()));
            row.add(format(snapshot.gyroY()));
            row.add(format(snapshot.gyroZ()));
            row.add(format(snapshot.gyroMagnitude()));
            row.add(format(snapshot.batteryPercent()));
            row.add(format(snapshot.packetReceptionRateCurrent()));
            row.add(format(snapshot.packetReceptionRateTrial()));
            row.add(format(snapshot.sensorTimestampMs()));
            row.add(escape(snapshot.availableChannels().stream().sorted().collect(Collectors.joining(";"))));
            for (String channel : dynamicChannels) {
                row.add(format(snapshot.channelValue(channel)));
            }
            builder.append(String.join(",", row)).append(System.lineSeparator());
        }

        return builder.toString();
    }

    private static String format(Double value) {
        if (value == null || Double.isNaN(value) || Double.isInfinite(value)) {
            return "";
        }
        return String.format(Locale.US, "%.6f", value);
    }

    private static String format(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "";
        }
        return String.format(Locale.US, "%.6f", value);
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (!value.contains(",") && !value.contains("\n") && !value.contains("\"") && !value.contains(";")) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
