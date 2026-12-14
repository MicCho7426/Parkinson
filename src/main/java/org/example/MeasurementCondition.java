package org.example;

/** Surface and eye-state combinations supported by the patient measurement workflow. */
public enum MeasurementCondition {
    FIRM_EYES_OPEN("Firm surface · Eyes opened", "firm_surface_eyes_opened"),
    FIRM_EYES_CLOSED("Firm surface · Eyes closed", "firm_surface_eyes_closed"),
    FOAM_EYES_OPEN("Foam surface · Eyes opened", "foam_surface_eyes_opened"),
    FOAM_EYES_CLOSED("Foam surface · Eyes closed", "foam_surface_eyes_closed");

    private final String displayName;
    private final String fileSuffix;

    MeasurementCondition(String displayName, String fileSuffix) {
        this.displayName = displayName;
        this.fileSuffix = fileSuffix;
    }

    public String fileSuffix() {
        return fileSuffix;
    }

    @Override
    public String toString() {
        return displayName;
    }
}

