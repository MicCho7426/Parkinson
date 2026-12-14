package org.example;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MeasurementFileNamingTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void shouldIncludeTrialNumberAndCreateUniqueConditionFileNames() throws Exception {
        Path first = MeasurementFileNaming.createUniqueCsvPath(
                temporaryDirectory, "Visit1", 1, MeasurementCondition.FIRM_EYES_OPEN);
        assertEquals("Visit1_trial_01_firm_surface_eyes_opened.csv", first.getFileName().toString());

        Files.createFile(first);
        Path second = MeasurementFileNaming.createUniqueCsvPath(
                temporaryDirectory, "Visit1.csv", 1, MeasurementCondition.FIRM_EYES_OPEN);
        assertEquals("Visit1_trial_01_firm_surface_eyes_opened_2.csv", second.getFileName().toString());
    }

    @Test
    void shouldPreviewTheSameFilenameThatWillBeCreated() {
        Path preview = MeasurementFileNaming.previewCsvPath(
                temporaryDirectory, "Visit1", 3, MeasurementCondition.FOAM_EYES_CLOSED);
        assertEquals("Visit1_trial_03_foam_surface_eyes_closed.csv", preview.getFileName().toString());
    }

    @Test
    void shouldSanitizeInvalidWindowsPathCharacters() {
        String safe = MeasurementFileNaming.sanitizeFilePart("  patient/name:trial?  ");
        assertFalse(safe.contains("/"));
        assertFalse(safe.contains(":"));
        assertFalse(safe.contains("?"));
    }
}


