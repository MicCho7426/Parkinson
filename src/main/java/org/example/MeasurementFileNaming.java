package org.example;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;

/** Builds safe, condition-specific CSV names for patient measurements. */
public final class MeasurementFileNaming {

    private MeasurementFileNaming() {
    }

    /** Replaces characters that are unsafe in file names and supplies a fallback for blank input. */
    public static String sanitizeFilePart(String input) {
        String normalized = Normalizer.normalize(input == null ? "" : input.trim(), Normalizer.Form.NFKC);
        String safe = normalized
                .replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]+", "_")
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[. ]+|[. ]+$", "");
        if (safe.isBlank()) {
            return "measurement";
        }
        String upper = safe.toUpperCase(Locale.ROOT);
        if (upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) {
            return "_" + safe;
        }
        return safe;
    }

    /** Creates the patient directory if needed, then returns a non-colliding CSV path. */
    public static Path createUniqueCsvPath(Path patientDirectory, String customName, int trialNumber,
                                           MeasurementCondition condition) throws IOException {
        Files.createDirectories(patientDirectory);
        return previewCsvPath(patientDirectory, customName, trialNumber, condition);
    }

    /**
     * Builds the next available trial and condition path without creating the directory.
     *
     * @throws IllegalArgumentException if {@code trialNumber} is less than one
     */
    public static Path previewCsvPath(Path patientDirectory, String customName, int trialNumber,
                                      MeasurementCondition condition) {
        if (trialNumber < 1) {
            throw new IllegalArgumentException("Trial number must be positive.");
        }
        String baseName = sanitizeFilePart(customName);
        if (baseName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            baseName = baseName.substring(0, baseName.length() - 4);
        }
        String stem = baseName + "_trial_" + String.format(Locale.ROOT, "%02d", trialNumber)
                + "_" + condition.fileSuffix();
        Path candidate = patientDirectory.resolve(stem + ".csv");
        int sequence = 2;
        while (Files.exists(candidate)) {
            candidate = patientDirectory.resolve(stem + "_" + sequence++ + ".csv");
        }
        return candidate;
    }
}


