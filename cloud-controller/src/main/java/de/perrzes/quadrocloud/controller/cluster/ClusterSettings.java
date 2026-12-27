package de.perrzes.quadrocloud.controller.cluster;

public record ClusterSettings(
        boolean behindEdge,
        boolean eulaAccepted,
        String localNode,
        int bedrockPort,
        String publicAddress,
        int javaPort) {}
