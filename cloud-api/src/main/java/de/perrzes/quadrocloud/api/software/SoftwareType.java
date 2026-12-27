package de.perrzes.quadrocloud.api.software;

public enum SoftwareType {
    PAPER,
    FOLIA,
    PURPUR,
    VELOCITY,
    CUSTOM;

    public boolean isProxy() {
        return this == VELOCITY;
    }

    public boolean isPaperBased() {
        return this == PAPER || this == FOLIA || this == PURPUR;
    }
}
