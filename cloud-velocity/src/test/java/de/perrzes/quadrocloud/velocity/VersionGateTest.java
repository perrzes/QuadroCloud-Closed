package de.perrzes.quadrocloud.velocity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.velocitypowered.api.network.ProtocolVersion;
import org.junit.jupiter.api.Test;

class VersionGateTest {
    @Test
    void playersBelowTheOldestVersionAreRefused() {
        assertFalse(VersionGate.allows("1.19.4", ProtocolVersion.MINECRAFT_1_19_3));
        assertTrue(VersionGate.allows("1.19.4", ProtocolVersion.MINECRAFT_1_19_4));
        assertTrue(VersionGate.allows("1.19.4", ProtocolVersion.MINECRAFT_26_3));
        assertTrue(VersionGate.allows("", ProtocolVersion.MINECRAFT_1_13));
    }
}
