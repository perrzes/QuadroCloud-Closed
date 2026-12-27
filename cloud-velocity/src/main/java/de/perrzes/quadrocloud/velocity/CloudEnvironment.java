package de.perrzes.quadrocloud.velocity;

import java.net.URI;
import java.util.Optional;

public record CloudEnvironment(URI controller, String token, String service) {
    static Optional<CloudEnvironment> read() {
        String controller = System.getenv("QUADRO_CONTROLLER");
        String token = System.getenv("QUADRO_TOKEN");
        String service = System.getenv("QUADRO_SERVICE");
        if (controller == null || token == null || service == null) {
            return Optional.empty();
        }
        return Optional.of(new CloudEnvironment(URI.create(controller), token, service));
    }
}
