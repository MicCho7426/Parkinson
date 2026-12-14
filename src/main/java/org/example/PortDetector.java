package org.example;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Discovers serial port names exposed by Windows; it does not identify connected devices. */
public final class PortDetector {

    private static final Pattern COM_PORT_PATTERN = Pattern.compile("\\bCOM\\d+\\b", Pattern.CASE_INSENSITIVE);

    private PortDetector() {
    }

    /**
     * Returns available COM port names in numeric order, or an empty list when discovery fails.
     *
     * <p>Discovery queries Windows port listings without opening or probing the ports.</p>
     */
    public static List<String> detectPorts() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return List.of();
        }

        Set<String> ports = new LinkedHashSet<>();
        ports.addAll(runAndParse("powershell.exe", "-NoProfile", "-Command", "[System.IO.Ports.SerialPort]::GetPortNames()"));
        if (ports.isEmpty()) {
            ports.addAll(runAndParse("reg", "query", "HKLM\\HARDWARE\\DEVICEMAP\\SERIALCOMM"));
        }

        return ports.stream()
                .sorted(Comparator.comparingInt(PortDetector::portNumber))
                .toList();
    }

    /** Extracts, normalizes, and de-duplicates COM names from command output. */
    static List<String> parsePorts(String commandOutput) {
        if (commandOutput == null || commandOutput.isBlank()) {
            return List.of();
        }

        Set<String> ports = new LinkedHashSet<>();
        Matcher matcher = COM_PORT_PATTERN.matcher(commandOutput);
        while (matcher.find()) {
            ports.add(matcher.group().toUpperCase(Locale.ROOT));
        }
        return new ArrayList<>(ports);
    }

    private static List<String> runAndParse(String... command) {
        Process process = null;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(3, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return List.of();
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return parsePorts(output);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return List.of();
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private static int portNumber(String portName) {
        try {
            return Integer.parseInt(portName.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ignored) {
            return Integer.MAX_VALUE;
        }
    }
}

