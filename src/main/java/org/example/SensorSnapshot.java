package org.example;

import java.util.Map;
import java.util.Set;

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

    public Double channelValue(String channelName) {
        if (channelName == null || channelName.isBlank()) {
            return null;
        }
        return channelValues.get(channelName);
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
}
