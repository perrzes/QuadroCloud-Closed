package de.perrzes.quadrocloud.shield.engine;

public record ShieldStats(
        int open,
        long accepted,
        long dropped,
        long kicked,
        long verified,
        int trusted,
        int banned,
        boolean underAttack) {}
