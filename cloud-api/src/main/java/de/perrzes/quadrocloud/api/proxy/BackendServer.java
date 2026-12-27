package de.perrzes.quadrocloud.api.proxy;

public record BackendServer(
        String name,
        String group,
        String host,
        int port,
        boolean lobby,
        int players,
        int maxPlayers,
        String minClientVersion) {}
