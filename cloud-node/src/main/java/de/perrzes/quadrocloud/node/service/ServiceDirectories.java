package de.perrzes.quadrocloud.node.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import java.nio.file.Path;

@Singleton
public final class ServiceDirectories {
    private final Path home;

    @Inject
    ServiceDirectories(@HomeDirectory Path home) {
        this.home = home;
    }

    public Path of(ServiceAssignment assignment) {
        return root(assignment.group().persistent()).resolve(assignment.id());
    }

    public Path root(boolean persistent) {
        return home.resolve("services").resolve(persistent ? "static" : "temp");
    }

    public Path templates() {
        return home.resolve("templates");
    }

    public Path logFile(String service) {
        return home.resolve("logs").resolve("services").resolve(service + ".log");
    }

    public Path crashLog(String service, long timestamp) {
        return home.resolve("logs").resolve("crashes").resolve(service + "-" + timestamp + ".log");
    }

    public Path sharedLibraries(String jarName) {
        return home.resolve("cache").resolve("paper-repo").resolve(jarName).toAbsolutePath();
    }
}
