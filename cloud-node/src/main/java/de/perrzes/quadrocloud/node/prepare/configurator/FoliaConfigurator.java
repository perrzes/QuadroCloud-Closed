package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;

public final class FoliaConfigurator extends PaperConfigurator {
    private static final Logger LOGGER = LoggerFactory.getLogger(FoliaConfigurator.class);
    private static final int RECOMMENDED_CORES = 16;

    @Override
    protected void customize(PreparationContext context, ConfigurationNode paperGlobal)
            throws SerializationException {
        int processors = Runtime.getRuntime().availableProcessors();
        int configured = context.group().folia().regionThreads();
        int threads =
                configured > 0
                        ? configured
                        : regionThreads(processors, context.group().maxPlayers());
        paperGlobal.node("threaded-regions", "threads").set(threads);
        LOGGER.info(
                "{}: Folia with {} region threads on {} CPU threads",
                context.assignment().id(),
                threads,
                processors);
        if (processors < RECOMMENDED_CORES) {
            LOGGER.warn(
                    "{}: Folia pays off from about {} cores, Paper is often faster below that",
                    context.assignment().id(),
                    RECOMMENDED_CORES);
        }
    }

    static int regionThreads(int processors, int players) {
        double blocks = players / 250.0;
        int reserved =
                (int) (Math.ceil(4 * blocks) + Math.ceil(3 * blocks) + Math.ceil(2 * blocks)) + 1;
        return Math.max(2, (int) (processors * 0.8) - reserved);
    }
}
