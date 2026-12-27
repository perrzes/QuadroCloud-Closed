package de.perrzes.quadrocloud.api.group;

public record ProxySettings(
        boolean onlineMode, String motd, int port, boolean bedrock, boolean consoles) {}
