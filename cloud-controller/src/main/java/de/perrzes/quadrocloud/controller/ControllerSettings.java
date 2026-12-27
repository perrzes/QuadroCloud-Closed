package de.perrzes.quadrocloud.controller;

public record ControllerSettings(String bind) {
    public static ControllerSettings defaults() {
        return new ControllerSettings("127.0.0.1:8585");
    }
}
