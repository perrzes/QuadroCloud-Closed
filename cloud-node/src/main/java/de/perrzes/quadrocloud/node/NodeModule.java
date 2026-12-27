package de.perrzes.quadrocloud.node;

import com.google.inject.AbstractModule;
import com.google.inject.Provider;
import com.google.inject.assistedinject.FactoryModuleBuilder;
import com.google.inject.multibindings.MapBinder;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.node.prepare.configurator.CustomServerConfigurator;
import de.perrzes.quadrocloud.node.prepare.configurator.FoliaConfigurator;
import de.perrzes.quadrocloud.node.prepare.configurator.PaperConfigurator;
import de.perrzes.quadrocloud.node.prepare.configurator.ServiceConfigurator;
import de.perrzes.quadrocloud.node.prepare.configurator.VelocityConfigurator;
import de.perrzes.quadrocloud.node.service.ManagedServiceFactory;
import de.perrzes.quadrocloud.node.software.ApiClient;
import de.perrzes.quadrocloud.node.software.DownloadSettings;
import de.perrzes.quadrocloud.node.software.PaperMcProvider;
import de.perrzes.quadrocloud.node.software.PurpurProvider;
import de.perrzes.quadrocloud.node.software.SoftwareProvider;

public final class NodeModule extends AbstractModule {
    private final NodeSettings nodeSettings;
    private final DownloadSettings downloadSettings;

    public NodeModule(NodeSettings nodeSettings, DownloadSettings downloadSettings) {
        this.nodeSettings = nodeSettings;
        this.downloadSettings = downloadSettings;
    }

    @Override
    protected void configure() {
        bind(NodeSettings.class).toInstance(nodeSettings);
        bind(DownloadSettings.class).toInstance(downloadSettings);
        install(new FactoryModuleBuilder().build(ManagedServiceFactory.class));
        bindSoftwareProviders();
        bindConfigurators();
    }

    private void bindSoftwareProviders() {
        MapBinder<SoftwareType, SoftwareProvider> providers =
                MapBinder.newMapBinder(binder(), SoftwareType.class, SoftwareProvider.class);
        Provider<ApiClient> client = getProvider(ApiClient.class);
        providers
                .addBinding(SoftwareType.PAPER)
                .toProvider(() -> new PaperMcProvider("paper", client.get()));
        providers
                .addBinding(SoftwareType.FOLIA)
                .toProvider(() -> new PaperMcProvider("folia", client.get()));
        providers
                .addBinding(SoftwareType.VELOCITY)
                .toProvider(() -> new PaperMcProvider("velocity", client.get()));
        providers
                .addBinding(SoftwareType.PURPUR)
                .toProvider(() -> new PurpurProvider(client.get()));
    }

    private void bindConfigurators() {
        MapBinder<SoftwareType, ServiceConfigurator> configurators =
                MapBinder.newMapBinder(binder(), SoftwareType.class, ServiceConfigurator.class);
        configurators.addBinding(SoftwareType.PAPER).to(PaperConfigurator.class);
        configurators.addBinding(SoftwareType.PURPUR).to(PaperConfigurator.class);
        configurators.addBinding(SoftwareType.FOLIA).to(FoliaConfigurator.class);
        configurators.addBinding(SoftwareType.VELOCITY).to(VelocityConfigurator.class);
        configurators.addBinding(SoftwareType.CUSTOM).to(CustomServerConfigurator.class);
    }
}
