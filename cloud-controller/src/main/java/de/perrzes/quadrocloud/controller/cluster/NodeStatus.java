package de.perrzes.quadrocloud.controller.cluster;

public record NodeStatus(
        String name, String address, int usedMemory, int maxMemory, int processors, int services) {}
