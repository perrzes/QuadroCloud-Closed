package de.perrzes.quadrocloud.api.cluster;

import de.perrzes.quadrocloud.api.service.ServiceState;

public record ServiceReport(
        String id,
        String group,
        long generation,
        ServiceState state,
        String host,
        int port,
        int bedrockPort,
        int players,
        int cpuPercent,
        String detail) {}
