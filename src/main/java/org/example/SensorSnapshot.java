package org.example;

import java.util.Map;
import java.util.Set;

/** Immutable normalized view of one received sensor packet and its available channel values. */
public record SensorSnapshot(
        double timeSeconds,
        long packetCount,
        double sampleRateHz,
        Double accelX,
        Double accelY,
        Double accelZ,
        Double gyroX,
        Double gyroY,
        Double gyroZ,
        Double batteryPercent,
        Double packetReceptionRateCurrent,
        Double packetReceptionRateTrial,
        Double sensorTimestampMs,
        Set<String> availableChannels,
        Map<String, Double> channelValues
) {

    public static final String DERIVED_ACCEL_MAGNITUDE = "Derived |Accel|";
    public static final String DERIVED_GYRO_MAGNITUDE = "Derived |Gyro|";
    public static final String DERIVED_SAMPLE_RATE = "Derived Sample rate";
    public static final String DERIVED_PACKET_RECEPTION = "Derived Packet reception";
    public static final String DERIVED_BATTERY_PERCENT = "Derived Battery";

    public SensorSnapshot {
        availableChannels = availableChannels == null ? Set.of() : Set.copyOf(availableChannels);
        channelValues = channelValues == null ? Map.of() : Map.copyOf(channelValues);
    }

    public boolean hasAcceleration() {
        return accelX != null && accelY != null && accelZ != null;
    }

    public boolean hasGyroscope() {
        return gyroX != null && gyroY != null && gyroZ != null;
    }

    /**
     * Looks up a raw or derived channel by name.
     *
     * @return the channel value, or {@code null} when the name is unknown or its value is absent
     */
    public Double channelValue(String channelName) {
        if (channelName == null || channelName.isBlank()) {
            return null;
        }
        return switch (channelName.trim()) {
            case DERIVED_ACCEL_MAGNITUDE -> finiteOrNull(accelMagnitude());
            case DERIVED_GYRO_MAGNITUDE -> finiteOrNull(gyroMagnitude());
            case DERIVED_SAMPLE_RATE -> finiteOrNull(sampleRateHz);
            case DERIVED_PACKET_RECEPTION -> packetReceptionRateCurrent != null
                    ? packetReceptionRateCurrent
                    : packetReceptionRateTrial;
            case DERIVED_BATTERY_PERCENT -> batteryPercent;
            default -> channelValues.get(channelName);
        };
    }

    public double accelMagnitude() {
        return magnitude(accelX, accelY, accelZ);
    }

    public double gyroMagnitude() {
        return magnitude(gyroX, gyroY, gyroZ);
    }

    private static double magnitude(Double x, Double y, Double z) {
        if (x == null || y == null || z == null) {
            return Double.NaN;
        }
        return Math.sqrt((x * x) + (y * y) + (z * z));
    }

    private static Double finiteOrNull(double value) {
        return Double.isFinite(value) ? value : null;
    }
}
