package de.perrzes.quadrocloud.launcher.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class WireGuardConfigsTest {
    @Test
    void derivesThePublicKey() {
        byte[] privateKey =
                HexFormat.of()
                        .parseHex(
                                "77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a");
        assertEquals(
                "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a",
                HexFormat.of().formatHex(WireGuardConfigs.publicKey(privateKey)));
    }
}
