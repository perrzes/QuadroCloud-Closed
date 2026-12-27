package de.perrzes.quadrocloud.shield.settings;

public record AttackSettings(
        int connectionsPerSecond,
        int loginsPerSecond,
        int durationSeconds,
        int admittedPerSecond) {}
