package org.example;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeasurementCaptureTest {

    @Test
    void shouldCapturePacketsUntilDurationAndRebaseTimesForCsv() {
        MeasurementCapture capture = new MeasurementCapture();
        capture.start(1_000_000_000L, 2.0);
        assertTrue(capture.accept(snapshot(10.0, 100), 1_100_000_000L));
        assertTrue(capture.accept(snapshot(10.5, 101), 2_000_000_000L));
        assertTrue(capture.isExpired(3_000_000_000L));
        assertFalse(capture.accept(snapshot(11.0, 102), 3_000_000_001L));

        List<SensorSnapshot> result = capture.finish();
        assertEquals(2, result.size());
        assertEquals(0.0, result.get(0).timeSeconds());
        assertEquals(0.5, result.get(1).timeSeconds());
        assertEquals(1L, result.get(0).packetCount());
        assertEquals(2L, result.get(1).packetCount());
        assertFalse(capture.isActive());
    }

    private SensorSnapshot snapshot(double timeSeconds, long packetCount) {
        return new SensorSnapshot(timeSeconds, packetCount, 128.0,
                1.0, 2.0, 3.0, 4.0, 5.0, 6.0,
                90.0, 99.0, 98.0, timeSeconds * 1000.0,
                Set.of("Accel_WR_X"), Map.of("Accel_WR_X", 1.0));
    }
}

