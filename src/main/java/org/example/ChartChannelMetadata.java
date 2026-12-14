package org.example;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Maps Shimmer channel aliases to readable chart labels, channel families, and units. */
final class ChartChannelMetadata {

    private static final Map<String, String> DISPLAY_NAMES = Map.ofEntries(
            Map.entry(SensorSnapshot.DERIVED_ACCEL_MAGNITUDE, "|Accel|"),
            Map.entry(SensorSnapshot.DERIVED_GYRO_MAGNITUDE, "|Gyro|"),
            Map.entry(SensorSnapshot.DERIVED_SAMPLE_RATE, "Sample rate"),
            Map.entry(SensorSnapshot.DERIVED_PACKET_RECEPTION, "Packet reception"),
            Map.entry(SensorSnapshot.DERIVED_BATTERY_PERCENT, "Battery"),
            Map.entry("Accel_WR_X", "Accel X"),
            Map.entry("Accel_WR_Y", "Accel Y"),
            Map.entry("Accel_WR_Z", "Accel Z"),
            Map.entry("Accel_LN_X", "Accel X"),
            Map.entry("Accel_LN_Y", "Accel Y"),
            Map.entry("Accel_LN_Z", "Accel Z"),
            Map.entry("Wide Range Accelerometer X", "Accel X"),
            Map.entry("Wide Range Accelerometer Y", "Accel Y"),
            Map.entry("Wide Range Accelerometer Z", "Accel Z"),
            Map.entry("Low Noise Accelerometer X", "Accel X"),
            Map.entry("Low Noise Accelerometer Y", "Accel Y"),
            Map.entry("Low Noise Accelerometer Z", "Accel Z"),
            Map.entry("Accelerometer X", "Accel X"),
            Map.entry("Accelerometer Y", "Accel Y"),
            Map.entry("Accelerometer Z", "Accel Z"),
            Map.entry("Gyro_X", "Gyro X"),
            Map.entry("Gyro_Y", "Gyro Y"),
            Map.entry("Gyro_Z", "Gyro Z"),
            Map.entry("Gyroscope X", "Gyro X"),
            Map.entry("Gyroscope Y", "Gyro Y"),
            Map.entry("Gyroscope Z", "Gyro Z"),
            Map.entry("Batt_Percentage", "Battery"),
            Map.entry("Battery Percentage", "Battery"),
            Map.entry("Battery Level", "Battery"),
            Map.entry("Packet_Reception_Rate_Current", "Packet reception current"),
            Map.entry("Packet Reception Rate Current", "Packet reception current"),
            Map.entry("Packet_Reception_Rate_Trial", "Packet reception trial"),
            Map.entry("Packet Reception Rate Trial", "Packet reception trial"),
            Map.entry("System_Timestamp_Plot_Zeroed", "Timestamp zeroed"),
            Map.entry("System Timestamp Plot Zeroed", "Timestamp zeroed"),
            Map.entry("System_Timestamp_Plot", "Timestamp"),
            Map.entry("System Timestamp Plot", "Timestamp"),
            Map.entry("Timestamp", "Timestamp")
    );

    private ChartChannelMetadata() {
    }

    /** Returns a concise display label, falling back to a prettified channel name. */
    static String displayName(String channelName) {
        if (channelName == null || channelName.isBlank()) {
            return "No channel";
        }
        String trimmed = channelName.trim();
        String mapped = DISPLAY_NAMES.get(trimmed);
        if (mapped != null) {
            return mapped;
        }
        return prettify(trimmed);
    }

    static String legendLabel(String channelName) {
        String displayName = displayName(channelName);
        String unit = unit(channelName);
        return unit == null ? displayName : displayName + " [" + unit + "]";
    }

    /** Builds an axis title that reflects the units and family of the selected channels. */
    static String axisTitle(List<String> channels) {
        List<String> selectedChannels = channels == null ? List.of() : channels.stream()
                .filter(channel -> channel != null && !channel.isBlank())
                .toList();
        if (selectedChannels.isEmpty()) {
            return "Sensor value";
        }

        Set<String> units = new LinkedHashSet<>();
        Set<ChannelFamily> families = new LinkedHashSet<>();
        for (String channel : selectedChannels) {
            String unit = unit(channel);
            if (unit != null) {
                units.add(unit);
            }
            families.add(detectFamily(channel));
        }

        if (units.isEmpty()) {
            return "Sensor value";
        }
        if (units.size() > 1) {
            return "Mixed units [" + String.join(" | ", units) + "]";
        }

        String unit = units.iterator().next();
        if (families.size() == 1) {
            ChannelFamily family = families.iterator().next();
            return switch (family) {
                case ACCELERATION -> "Acceleration [" + unit + "]";
                case GYROSCOPE -> "Angular velocity [" + unit + "]";
                case BATTERY -> "Battery [" + unit + "]";
                case PACKET_RECEPTION -> "Packet reception [" + unit + "]";
                case SAMPLE_RATE -> "Sample rate [" + unit + "]";
                case TIMESTAMP -> "Timestamp [" + unit + "]";
                case PACKET_COUNT -> "Packets [" + unit + "]";
                case OTHER -> "Sensor value [" + unit + "]";
            };
        }
        return "Sensor value [" + unit + "]";
    }

    /** Returns the expected unit for a recognized channel, or {@code null} if unknown. */
    static String unit(String channelName) {
        if (channelName == null || channelName.isBlank()) {
            return null;
        }
        return switch (detectFamily(channelName)) {
            case ACCELERATION -> "m/s²";
            case GYROSCOPE -> "deg/s";
            case BATTERY, PACKET_RECEPTION -> "%";
            case SAMPLE_RATE -> "Hz";
            case TIMESTAMP -> "ms";
            case PACKET_COUNT -> "packets";
            case OTHER -> null;
        };
    }

    private static ChannelFamily detectFamily(String channelName) {
        String normalized = channelName.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals(SensorSnapshot.DERIVED_ACCEL_MAGNITUDE.toLowerCase(Locale.ROOT))
                || normalized.contains("accel")
                || normalized.contains("accelerometer")) {
            return ChannelFamily.ACCELERATION;
        }
        if (normalized.equals(SensorSnapshot.DERIVED_GYRO_MAGNITUDE.toLowerCase(Locale.ROOT))
                || normalized.contains("gyro")
                || normalized.contains("gyroscope")) {
            return ChannelFamily.GYROSCOPE;
        }
        if (normalized.equals(SensorSnapshot.DERIVED_BATTERY_PERCENT.toLowerCase(Locale.ROOT))
                || normalized.contains("battery")
                || normalized.contains("batt")) {
            return ChannelFamily.BATTERY;
        }
        if (normalized.equals(SensorSnapshot.DERIVED_PACKET_RECEPTION.toLowerCase(Locale.ROOT))
                || normalized.contains("packet_reception")
                || normalized.contains("packet reception")) {
            return ChannelFamily.PACKET_RECEPTION;
        }
        if (normalized.equals(SensorSnapshot.DERIVED_SAMPLE_RATE.toLowerCase(Locale.ROOT))
                || normalized.contains("sample rate")) {
            return ChannelFamily.SAMPLE_RATE;
        }
        if (normalized.contains("timestamp")) {
            return ChannelFamily.TIMESTAMP;
        }
        if (normalized.contains("packet count")) {
            return ChannelFamily.PACKET_COUNT;
        }
        return ChannelFamily.OTHER;
    }

    private static String prettify(String channelName) {
        return channelName.replace('_', ' ').replaceAll("\\s+", " ").trim();
    }

    private enum ChannelFamily {
        ACCELERATION,
        GYROSCOPE,
        BATTERY,
        PACKET_RECEPTION,
        SAMPLE_RATE,
        TIMESTAMP,
        PACKET_COUNT,
        OTHER
    }
}

