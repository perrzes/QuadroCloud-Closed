package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.util.Map;

public interface ServiceConfigurator {
    void configure(PreparationContext context) throws IOException;

    Map<String, String> environment(PreparationContext context);
}
