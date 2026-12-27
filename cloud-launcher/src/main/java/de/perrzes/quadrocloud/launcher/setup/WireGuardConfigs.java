package de.perrzes.quadrocloud.launcher.setup;

import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;
import java.security.spec.XECPrivateKeySpec;
import java.security.spec.XECPublicKeySpec;
import java.util.Base64;
import java.util.List;
import javax.crypto.KeyAgreement;

public final class WireGuardConfigs {
    private static final String ORIGIN = "10.77.0.2";
    private static final int PORT = 51820;

    private WireGuardConfigs() {}

    public static Path write(Path home, List<String> edges) throws IOException {
        if (edges.isEmpty() || edges.size() > 200) {
            throw new IllegalArgumentException("Give the public IP of at least one edge server");
        }
        Path directory = home.resolve("wireguard");
        Files.createDirectories(directory);
        byte[] originKey = privateKey();
        StringBuilder origin =
                new StringBuilder("[Interface]\nPrivateKey = ")
                        .append(encode(originKey))
                        .append("\nAddress = " + ORIGIN + "/32\n");
        for (int i = 0; i < edges.size(); i++) {
            String endpoint = NetworkAddresses.literal(edges.get(i)).getHostAddress();
            if (endpoint.contains(":")) {
                endpoint = "[" + endpoint + "]";
            }
            byte[] edgeKey = privateKey();
            String shared = encode(random());
            String address = "10.77.0." + (10 + i);
            save(
                    directory.resolve("edge-" + (i + 1) + ".conf"),
                    """
                    [Interface]
                    PrivateKey = %s
                    Address = %s/32
                    ListenPort = %d

                    [Peer]
                    PublicKey = %s
                    PresharedKey = %s
                    AllowedIPs = %s/32
                    """
                            .formatted(
                                    encode(edgeKey),
                                    address,
                                    PORT,
                                    encode(publicKey(originKey)),
                                    shared,
                                    ORIGIN));
            origin.append(
                    """

                    [Peer]
                    PublicKey = %s
                    PresharedKey = %s
                    Endpoint = %s:%d
                    AllowedIPs = %s/32
                    PersistentKeepalive = 25
                    """
                            .formatted(
                                    encode(publicKey(edgeKey)), shared, endpoint, PORT, address));
        }
        save(directory.resolve("origin.conf"), origin.toString());
        return directory;
    }

    static byte[] publicKey(byte[] privateKey) {
        try {
            KeyFactory factory = KeyFactory.getInstance("X25519");
            KeyAgreement agreement = KeyAgreement.getInstance("X25519");
            agreement.init(
                    factory.generatePrivate(
                            new XECPrivateKeySpec(NamedParameterSpec.X25519, privateKey)));
            agreement.doPhase(
                    factory.generatePublic(
                            new XECPublicKeySpec(NamedParameterSpec.X25519, BigInteger.valueOf(9))),
                    true);
            return agreement.generateSecret();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("X25519 is not available", e);
        }
    }

    private static byte[] privateKey() {
        byte[] key = random();
        key[0] &= (byte) 248;
        key[31] &= 127;
        key[31] |= 64;
        return key;
    }

    private static byte[] random() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private static String encode(byte[] key) {
        return Base64.getEncoder().encodeToString(key);
    }

    private static void save(Path file, String content) throws IOException {
        Files.writeString(file, content);
        FileOperations.restrictToOwner(file);
    }
}
