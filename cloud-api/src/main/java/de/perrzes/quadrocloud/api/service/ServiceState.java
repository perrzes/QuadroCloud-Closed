package de.perrzes.quadrocloud.api.service;

public enum ServiceState {
    PENDING,
    PREPARING,
    STARTING,
    RUNNING,
    STOPPING,
    STOPPED,
    CRASHED;

    public boolean isFinished() {
        return this == STOPPED || this == CRASHED;
    }
}
