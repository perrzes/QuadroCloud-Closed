package de.perrzes.quadrocloud.node.prepare.configurator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.perrzes.quadrocloud.api.cluster.BedrockSetup;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.io.Reader;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfiguratorTest {
    @Test
    void paperOnlyAcceptsPlayersFromTheProxy(@TempDir Path directory) throws IOException {
        Files.writeString(
                directory.resolve("server.properties"),
                "online-mode=true\nenable-rcon=true\nserver-ip=0.0.0.0\nmotd=keep\n");
        new PaperConfigurator().configure(context(directory, true));

        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(directory.resolve("server.properties"))) {
            properties.load(reader);
        }
        assertEquals("127.0.0.1", properties.getProperty("server-ip"));
        assertEquals("false", properties.getProperty("online-mode"));
        assertEquals("false", properties.getProperty("enable-rcon"));
        assertEquals("false", properties.getProperty("white-list"));
        assertEquals("keep", properties.getProperty("motd"));
        String paper = Files.readString(directory.resolve("config/paper-global.yml"));
        assertTrue(paper.contains("forwarding-test-secret"));
    }

    @Test
    void serversDoNotStartWithoutTheEula(@TempDir Path directory) {
        assertThrows(
                IOException.class,
                () -> new PaperConfigurator().configure(context(directory, false)));
    }

    @Test
    void foliaLeavesRoomForOtherThreads() {
        assertEquals(2, FoliaConfigurator.regionThreads(4, 100));
        assertTrue(FoliaConfigurator.regionThreads(32, 200) < 32);
    }

    private static PreparationContext context(Path directory, boolean eula) {
        ServiceAssignment assignment =
                new ServiceAssignment(
                        "lobby-1",
                        GroupDefinition.defaults("lobby", SoftwareType.PAPER),
                        1,
                        "forwarding-test-secret",
                        "",
                        "",
                        "",
                        true,
                        true,
                        eula,
                        BedrockSetup.DISABLED);
        return new PreparationContext(
                assignment,
                directory,
                new InetSocketAddress("127.0.0.1", 30000),
                directory.resolve("paper.jar"),
                null);
    }
}
