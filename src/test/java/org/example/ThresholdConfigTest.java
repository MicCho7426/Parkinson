package org.example;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ThresholdConfigTest {

    @Test
    void shouldReportThresholdViolations() {
        ThresholdConfig config = new ThresholdConfig(15.0, 250.0, 20.0, 95.0, 100.0);
        SensorSnapshot snapshot = new SensorSnapshot(
                1.0,
                128,
                80.0,
                12.0,
                12.0,
                2.0,
                200.0,
                200.0,
                100.0,
                10.0,
                90.0,
                92.0,
                1000.0,
                Set.of("Gyro_X", "Accel_WR_X"),
                Map.of("Gyro_X", 200.0, "Accel_WR_X", 12.0));

        var warnings = config.evaluate(snapshot);

        assertTrue(warnings.stream().anyMatch(text -> text.contains("Acceleration magnitude is above threshold")));
        assertTrue(warnings.stream().anyMatch(text -> text.contains("Gyroscope magnitude is above threshold")));
        assertTrue(warnings.stream().anyMatch(text -> text.contains("Battery is low")));
        assertTrue(warnings.stream().anyMatch(text -> text.contains("Packet reception quality dropped")));
        assertTrue(warnings.stream().anyMatch(text -> text.contains("Effective sample rate is low")));
    }

    @Test
    void shouldReportCleanStateWhenValuesAreWithinThresholds() {
        ThresholdConfig config = ThresholdConfig.defaults();
        SensorSnapshot snapshot = new SensorSnapshot(
                1.5,
                256,
                128.0,
                0.2,
                0.3,
                9.7,
                2.0,
                1.0,
                0.5,
                85.0,
                99.0,
                99.0,
                1500.0,
                Set.of(),
                Map.of());

        var warnings = config.evaluate(snapshot);

        assertTrue(warnings.size() == 1 && warnings.get(0).startsWith("No alerts"));
    }
}
