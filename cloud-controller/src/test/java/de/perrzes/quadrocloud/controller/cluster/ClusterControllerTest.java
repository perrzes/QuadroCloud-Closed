package de.perrzes.quadrocloud.controller.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.google.inject.Guice;
import com.google.inject.Injector;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.cluster.NodeInstructions;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.cluster.ServiceReport;
import de.perrzes.quadrocloud.api.service.ServiceState;
import de.perrzes.quadrocloud.common.inject.CommonModule;
import de.perrzes.quadrocloud.controller.ControllerModule;
import de.perrzes.quadrocloud.controller.ControllerSettings;
import de.perrzes.quadrocloud.controller.group.GroupRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClusterControllerTest {
    private ClusterController cluster;

    @BeforeEach
    void setUp(@TempDir Path home) throws IOException {
        Files.createDirectories(home.resolve("groups"));
        Files.writeString(
                home.resolve("groups/lobby.yml"),
                """
                software: paper
                memory: 512
                lobby: true
                maxPlayers: 10
                scaling:
                  min: 1
                  max: 3
                """);
        Injector injector =
                Guice.createInjector(
                        new CommonModule(home),
                        new ControllerModule(
                                ControllerSettings.defaults(),
                                new ClusterSettings(
                                        true, true, "local", 19132, "play.example.com", 25565)));
        injector.getInstance(GroupRegistry.class).load();
        cluster = injector.getInstance(ClusterController.class);
    }

    @Test
    void keepsTheMinimumAndScalesWhenBusy() {
        heartbeat(List.of());
        cluster.reconcile();
        ServiceAssignment first = heartbeat(List.of()).services().get(0);
        assertEquals("lobby-1", first.id());

        heartbeat(List.of(report(first, ServiceState.RUNNING, 8)));
        cluster.reconcile();
        assertEquals(
                2, heartbeat(List.of(report(first, ServiceState.RUNNING, 8))).services().size());
    }

    @Test
    void replacesCrashedServicesAndPausesAfterThreeCrashes() {
        heartbeat(List.of());
        for (int crash = 0; crash < 3; crash++) {
            cluster.reconcile();
            ServiceAssignment service = heartbeat(List.of()).services().get(0);
            heartbeat(List.of(report(service, ServiceState.CRASHED, 0)));
            heartbeat(List.of());
        }
        cluster.reconcile();
        assertEquals(0, heartbeat(List.of()).services().size());
    }

    @Test
    void restartChangesTheGeneration() {
        heartbeat(List.of());
        cluster.reconcile();
        ServiceAssignment before = heartbeat(List.of()).services().get(0);
        cluster.restart("lobby-1");
        ServiceAssignment after = heartbeat(List.of()).services().get(0);
        assertNotEquals(before.generation(), after.generation());
    }

    @Test
    void stoppedGroupsStayStopped() {
        heartbeat(List.of());
        cluster.reconcile();
        cluster.stop("lobby");
        heartbeat(List.of());
        cluster.reconcile();
        assertEquals(0, heartbeat(List.of()).services().size());
    }

    private NodeInstructions heartbeat(List<ServiceReport> reports) {
        return cluster.heartbeat(
                new NodeHeartbeat("local", "127.0.0.1", 8192, 8, reports, Map.of()));
    }

    private static ServiceReport report(
            ServiceAssignment service, ServiceState state, int players) {
        return new ServiceReport(
                service.id(),
                service.group().name(),
                service.generation(),
                state,
                "127.0.0.1",
                30000,
                0,
                players,
                0,
                "");
    }
}
