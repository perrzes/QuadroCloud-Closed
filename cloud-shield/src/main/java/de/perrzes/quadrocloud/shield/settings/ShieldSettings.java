package de.perrzes.quadrocloud.shield.settings;

import java.util.List;

public record ShieldSettings(
        int connectionsPerSecondPerIp,
        int connectionBurstPerIp,
        int maxConnectionsPerIp,
        int connectionsPerSecondPerSubnet,
        int loginsPerMinutePerIp,
        int namesPerIp,
        int maxConnections,
        int maxNewConnectionsPerSecond,
        int clientKilobytesPerSecond,
        AttackSettings attack,
        VerificationSettings verification,
        int strikesForBan,
        int banSeconds,
        int trustAfterSeconds,
        int trustDays,
        boolean maskAddresses,
        String usernamePattern,
        List<String> blockedNames,
        List<String> allow,
        List<String> block,
        MessageSettings messages) {

    public ShieldSettings {
        blockedNames = blockedNames == null ? List.of() : List.copyOf(blockedNames);
        allow = allow == null ? List.of() : List.copyOf(allow);
        block = block == null ? List.of() : List.copyOf(block);
    }

    public static ShieldSettings defaults() {
        return new ShieldSettings(
                4,
                12,
                5,
                40,
                15,
                6,
                10_000,
                500,
                512,
                new AttackSettings(60, 8, 120, 15),
                new VerificationSettings(1500, 60),
                20,
                600,
                120,
                30,
                true,
                "[A-Za-z0-9_]{1,16}",
                List.of(),
                List.of(),
                List.of(),
                MessageSettings.defaults());
    }
}
