package org.example;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SensorSnapshotTest {

    @Test
    void shouldExposeDerivedChartChannelsViaChannelValue() {
        SensorSnapshot snapshot = new SensorSnapshot(
                2.0,
                10,
                128.0,
                3.0,
                4.0,
                12.0,
                5.0,
                0.0,
                12.0,
                90.0,
                98.5,
                97.0,
                2000.0,
                Set.of("Accel_WR_X"),
                Map.of("Accel_WR_X", 3.0));

        assertEquals(13.0, snapshot.channelValue(SensorSnapshot.DERIVED_ACCEL_MAGNITUDE));
        assertEquals(13.0, snapshot.channelValue(SensorSnapshot.DERIVED_GYRO_MAGNITUDE));
        assertEquals(128.0, snapshot.channelValue(SensorSnapshot.DERIVED_SAMPLE_RATE));
        assertEquals(98.5, snapshot.channelValue(SensorSnapshot.DERIVED_PACKET_RECEPTION));
        assertEquals(90.0, snapshot.channelValue(SensorSnapshot.DERIVED_BATTERY_PERCENT));
    }

    @Test
    void shouldFallBackToTrialReceptionRateWhenCurrentRateIsMissing() {
        SensorSnapshot snapshot = new SensorSnapshot(
                0.0,
                1,
                Double.NaN,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                94.0,
                null,
                Set.of(),
                Map.of());

        assertEquals(94.0, snapshot.channelValue(SensorSnapshot.DERIVED_PACKET_RECEPTION));
        assertNull(snapshot.channelValue(SensorSnapshot.DERIVED_ACCEL_MAGNITUDE));
    }
}

