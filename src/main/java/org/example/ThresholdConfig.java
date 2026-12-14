package org.example;

import java.util.ArrayList;
import java.util.List;

/** Thresholds used to evaluate sensor, battery, reception, and effective-rate values. */
public record ThresholdConfig(
        double maxAccelMagnitude,
        double maxGyroMagnitude,
        double minBatteryPercent,
        double minPacketReceptionRate,
        double minSampleRateHz
) {

    public static ThresholdConfig defaults() {
        return new ThresholdConfig(15.0, 250.0, 20.0, 95.0, 100.0);
    }

    /** Returns human-readable alerts, or a single all-clear message when no threshold is crossed. */
    public List<String> evaluate(SensorSnapshot snapshot) {
        List<String> warnings = new ArrayList<>();

        if (snapshot == null) {
            warnings.add("No measurement data yet — start streaming to see live values.");
            return warnings;
        }

        if (!Double.isNaN(snapshot.accelMagnitude()) && snapshot.accelMagnitude() > maxAccelMagnitude) {
            warnings.add(String.format("Acceleration magnitude is above threshold: %.2f m/s² > %.2f m/s²", snapshot.accelMagnitude(), maxAccelMagnitude));
        }

        if (!Double.isNaN(snapshot.gyroMagnitude()) && snapshot.gyroMagnitude() > maxGyroMagnitude) {
            warnings.add(String.format("Gyroscope magnitude is above threshold: %.2f deg/s > %.2f deg/s", snapshot.gyroMagnitude(), maxGyroMagnitude));
        }

        if (snapshot.batteryPercent() != null && snapshot.batteryPercent() < minBatteryPercent) {
            warnings.add(String.format("Battery is low: %.1f%% < %.1f%%", snapshot.batteryPercent(), minBatteryPercent));
        }

        Double receptionRate = snapshot.packetReceptionRateCurrent() != null
                ? snapshot.packetReceptionRateCurrent()
                : snapshot.packetReceptionRateTrial();
        if (receptionRate != null && receptionRate < minPacketReceptionRate) {
            warnings.add(String.format("Packet reception quality dropped: %.1f%% < %.1f%%", receptionRate, minPacketReceptionRate));
        }

        if (!Double.isNaN(snapshot.sampleRateHz()) && snapshot.sampleRateHz() > 0.0 && snapshot.sampleRateHz() < minSampleRateHz) {
            warnings.add(String.format("Effective sample rate is low: %.1f Hz < %.1f Hz", snapshot.sampleRateHz(), minSampleRateHz));
        }

        if (warnings.isEmpty()) {
            warnings.add("No alerts — all monitored values are within configured thresholds.");
        }

        return warnings;
    }
}
