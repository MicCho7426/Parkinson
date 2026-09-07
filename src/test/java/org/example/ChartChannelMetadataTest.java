package org.example;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChartChannelMetadataTest {

    @Test
    void shouldMapShimmerChannelsToFriendlyLegendLabels() {
        assertEquals("Accel X [m/s²]", ChartChannelMetadata.legendLabel("Accel_WR_X"));
        assertEquals("Gyro Z [deg/s]", ChartChannelMetadata.legendLabel("Gyroscope Z"));
        assertEquals("Battery [%]", ChartChannelMetadata.legendLabel("Batt_Percentage"));
        assertEquals("|Accel| [m/s²]", ChartChannelMetadata.legendLabel(SensorSnapshot.DERIVED_ACCEL_MAGNITUDE));
    }

    @Test
    void shouldBuildSpecificAxisTitleForSingleSensorFamily() {
        String title = ChartChannelMetadata.axisTitle(List.of("Accel_WR_X", "Accel_WR_Y", SensorSnapshot.DERIVED_ACCEL_MAGNITUDE));

        assertEquals("Acceleration [m/s²]", title);
    }

    @Test
    void shouldBuildMixedAxisTitleWhenUnitsDiffer() {
        String title = ChartChannelMetadata.axisTitle(List.of("Accel_WR_X", "Gyro_X", SensorSnapshot.DERIVED_BATTERY_PERCENT));

        assertEquals("Mixed units [m/s² | deg/s | %]", title);
    }

    @Test
    void shouldBuildGenericAxisTitleForUnknownChannels() {
        assertEquals("Sensor value", ChartChannelMetadata.axisTitle(List.of("Custom_Channel")));
        assertEquals("Custom Channel", ChartChannelMetadata.displayName("Custom_Channel"));
    }
}

