package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import java.util.HashMap;
import java.util.Map;

final class DatabaseEnvironment {
    private DatabaseEnvironment() {}

    static Map<String, String> with(ServiceAssignment assignment, Map<String, String> own) {
        Map<String, String> environment = new HashMap<>(own);
        environment.put("QUADRO_DATABASE_URL", assignment.controllerUrl());
        environment.put("QUADRO_DATABASE_TOKEN", assignment.databaseToken());
        environment.put("QUADRO_SERVICE", assignment.id());
        return environment;
    }
}
