package de.perrzes.quadrocloud.api.group;

public record ScalingSettings(
        int min, int max, int spare, int startAtPercent, int stopIdleSeconds) {}
