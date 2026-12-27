package de.perrzes.quadrocloud.controller.cluster;

import de.perrzes.quadrocloud.api.service.ServiceState;

public record ServiceStatus(
        String id,
        String group,
        String node,
        ServiceState state,
        String host,
        int port,
        int players,
        int maxPlayers,
        int cpuPercent,
        int memory) {}
