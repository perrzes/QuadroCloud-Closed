package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.proxy.ProxyServer;
import java.util.Optional;
import org.slf4j.Logger;

public final class ParentWatch {
    private final ProxyServer proxy;
    private final Logger logger;

    @Inject
    ParentWatch(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    void start() {
        String value = System.getenv("QUADRO_PARENT_PID");
        if (value == null || !value.matches("\\d{1,19}")) {
            return;
        }
        Optional<ProcessHandle> parent = ProcessHandle.of(Long.parseLong(value));
        if (parent.isEmpty()) {
            shutdown();
        } else {
            parent.get().onExit().thenRun(this::shutdown);
        }
    }

    private void shutdown() {
        logger.error("The cloud process is gone, stopping this proxy");
        proxy.shutdown();
    }
}
