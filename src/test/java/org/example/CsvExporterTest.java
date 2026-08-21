package org.example;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvExporterTest {

    @Test
    void shouldRenderCsvWithDynamicChannelColumns() {
        SensorSnapshot snapshot = new SensorSnapshot(
                1.25,
                42,
                128.0,
                1.0,
                2.0,
                3.0,
                4.0,
                5.0,
                6.0,
                80.0,
                98.0,
                97.0,
                1234.0,
                Set.of("Accel_WR_X", "Gyro_X"),
                Map.of("Accel_WR_X", 1.0, "Gyro_X", 4.0, "Custom_Channel", 7.5));

        String csv = CsvExporter.toCsv(List.of(snapshot));

        assertTrue(csv.contains("channel:Accel_WR_X"));
        assertTrue(csv.contains("channel:Custom_Channel"));
        assertTrue(csv.contains("channel:Gyro_X"));
        assertTrue(csv.contains("42"));
        assertTrue(csv.contains("7.500000"));
        assertTrue(csv.contains("\"Accel_WR_X;Gyro_X\""));
    }
}

