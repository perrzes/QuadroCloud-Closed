package de.perrzes.quadrocloud.common.inject;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.json.GsonFactory;
import java.nio.file.Path;
import java.time.Clock;

public final class CommonModule extends AbstractModule {
    private final Path home;

    public CommonModule(Path home) {
        this.home = home;
    }

    @Override
    protected void configure() {
        bind(Path.class).annotatedWith(HomeDirectory.class).toInstance(home);
        bind(Clock.class).toInstance(Clock.systemUTC());
    }

    @Provides
    @Singleton
    Gson gson() {
        return GsonFactory.create();
    }
}
