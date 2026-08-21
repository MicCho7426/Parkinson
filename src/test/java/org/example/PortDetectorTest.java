package org.example;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortDetectorTest {

    @Test
    void shouldParseComPortsFromRegistryLikeOutput() {
        String output = """
                HKEY_LOCAL_MACHINE\\HARDWARE\\DEVICEMAP\\SERIALCOMM
                    \\Device\\BthModem0    REG_SZ    COM6
                    \\Device\\BthModem1    REG_SZ    COM14
                    \\Device\\Serial0      REG_SZ    COM3
                """;

        List<String> ports = PortDetector.parsePorts(output);

        assertEquals(List.of("COM6", "COM14", "COM3"), ports);
    }

    @Test
    void shouldDeduplicatePortsAndNormalizeCase() {
        String output = "com6\nCOM6\nCom10\n";

        List<String> ports = PortDetector.parsePorts(output);

        assertEquals(List.of("COM6", "COM10"), ports);
    }
}

