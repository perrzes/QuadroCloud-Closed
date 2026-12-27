package de.perrzes.quadrocloud.controller.security;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

@Singleton
public final class SecretStore {
    private final String forwardingSecret;
    private final String nodeToken;
    private final String proxyToken;
    private final String edgeToken;
    private final String databaseToken;
    private final String bedrockIdentity;

    @Inject
    SecretStore(@HomeDirectory Path home) throws IOException {
        Path directory = home.resolve("data").resolve("secrets");
        this.bedrockIdentity = loadOrCreateIdentity(directory.resolve("bedrock-identity.pem"));
        this.forwardingSecret = loadOrCreate(directory.resolve("forwarding.secret"));
        this.nodeToken = loadOrCreate(directory.resolve("node.token"));
        this.proxyToken = loadOrCreate(directory.resolve("proxy.token"));
        this.edgeToken = loadOrCreate(directory.resolve("edge.token"));
        this.databaseToken = loadOrCreate(directory.resolve("database.token"));
    }

    public String forwardingSecret() {
        return forwardingSecret;
    }

    public String nodeToken() {
        return nodeToken;
    }

    public String proxyToken() {
        return proxyToken;
    }

    public String edgeToken() {
        return edgeToken;
    }

    public String databaseToken() {
        return databaseToken;
    }

    public String bedrockIdentity() {
        return bedrockIdentity;
    }

    private static String loadOrCreateIdentity(Path file) throws IOException {
        if (Files.exists(file)) {
            return Files.readString(file);
        }
        String identity = BedrockIdentity.generate();
        FileOperations.writeAtomic(file, identity);
        FileOperations.restrictToOwner(file);
        return identity;
    }

    private static String loadOrCreate(Path file) throws IOException {
        if (Files.exists(file)) {
            String existing = Files.readString(file).strip();
            if (!existing.isEmpty()) {
                return existing;
            }
        }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        FileOperations.writeAtomic(file, secret);
        FileOperations.restrictToOwner(file);
        return secret;
    }
}
