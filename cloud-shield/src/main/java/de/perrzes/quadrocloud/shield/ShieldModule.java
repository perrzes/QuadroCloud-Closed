package de.perrzes.quadrocloud.shield;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import com.google.inject.multibindings.OptionalBinder;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.util.Optional;

public final class ShieldModule extends AbstractModule {
    private final ShieldSettings shieldSettings;
    private final EdgeSettings edgeSettings;

    public ShieldModule(ShieldSettings shieldSettings, EdgeSettings edgeSettings) {
        this.shieldSettings = shieldSettings;
        this.edgeSettings = edgeSettings;
    }

    @Override
    protected void configure() {
        bind(ShieldSettings.class).toInstance(shieldSettings);
        bind(EdgeSettings.class).toInstance(edgeSettings);
        OptionalBinder.newOptionalBinder(binder(), PackSource.class)
                .setDefault()
                .toInstance(sha1 -> Optional.empty());
        Multibinder.newSetBinder(binder(), ConsoleCommand.class)
                .addBinding()
                .to(ShieldCommand.class);
    }
}
