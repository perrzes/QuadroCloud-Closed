package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CustomServerConfigurator implements ServiceConfigurator {
    private static final Logger LOGGER = LoggerFactory.getLogger(CustomServerConfigurator.class);

    @Override
    public void configure(PreparationContext context) throws IOException {
        ServerProperties.write(context);
        LOGGER.warn(
                "{}: custom software must verify Velocity modern forwarding itself"
                        + " (secret in PAPER_VELOCITY_SECRET)",
                context.assignment().id());
    }

    @Override
    public Map<String, String> environment(PreparationContext context) {
        return DatabaseEnvironment.with(
                context.assignment(),
                Map.of("PAPER_VELOCITY_SECRET", context.assignment().forwardingSecret()));
    }
}
