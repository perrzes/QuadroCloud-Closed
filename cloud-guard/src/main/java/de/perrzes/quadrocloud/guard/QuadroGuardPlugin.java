package de.perrzes.quadrocloud.guard;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.util.Objects;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class QuadroGuardPlugin extends JavaPlugin {
    private HealthMonitor health;

    @Override
    public void onLoad() {
        ProxyOnly.protect(getLogger());
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        GuardSettings settings = GuardSettings.read(getConfig());
        Injector injector =
                Guice.createInjector(
                        new AbstractModule() {
                            @Override
                            protected void configure() {
                                bind(Plugin.class).toInstance(QuadroGuardPlugin.this);
                                bind(GuardSettings.class).toInstance(settings);
                            }
                        });
        PluginManager events = getServer().getPluginManager();
        events.registerEvents(injector.getInstance(LagListener.class), this);
        events.registerEvents(injector.getInstance(ExploitListener.class), this);
        Objects.requireNonNull(getCommand("quadroguard"))
                .setExecutor(injector.getInstance(GuardCommand.class));
        health = injector.getInstance(HealthMonitor.class);
        health.start();
        injector.getInstance(ParentWatch.class).start();
    }

    @Override
    public void onDisable() {
        if (health != null) {
            health.stopping();
        }
    }
}
