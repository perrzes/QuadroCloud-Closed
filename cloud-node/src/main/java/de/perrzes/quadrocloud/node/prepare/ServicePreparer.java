package de.perrzes.quadrocloud.node.prepare;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.node.prepare.compat.ViaInstaller;
import de.perrzes.quadrocloud.node.prepare.configurator.ServiceConfigurator;
import de.perrzes.quadrocloud.node.prepare.crossplay.CrossplayInstaller;
import de.perrzes.quadrocloud.node.service.ServiceDirectories;
import de.perrzes.quadrocloud.node.software.Artifact;
import de.perrzes.quadrocloud.node.software.JavaRuntimeLocator;
import de.perrzes.quadrocloud.node.software.JvmArguments;
import de.perrzes.quadrocloud.node.software.SoftwareRepository;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Singleton
public final class ServicePreparer {
    private final ServiceDirectories directories;
    private final TemplateInstaller templates;
    private final SoftwareRepository software;
    private final JavaRuntimeLocator javaRuntimes;
    private final Map<SoftwareType, ServiceConfigurator> configurators;
    private final CrossplayInstaller crossplay;
    private final ViaInstaller clientVersions;

    @Inject
    ServicePreparer(
            ServiceDirectories directories,
            TemplateInstaller templates,
            SoftwareRepository software,
            JavaRuntimeLocator javaRuntimes,
            Map<SoftwareType, ServiceConfigurator> configurators,
            CrossplayInstaller crossplay,
            ViaInstaller clientVersions) {
        this.directories = directories;
        this.templates = templates;
        this.software = software;
        this.javaRuntimes = javaRuntimes;
        this.configurators = configurators;
        this.crossplay = crossplay;
        this.clientVersions = clientVersions;
    }

    public LaunchPlan prepare(
            ServiceAssignment assignment, InetSocketAddress listen, InetSocketAddress bedrockListen)
            throws IOException, InterruptedException {
        GroupDefinition group = assignment.group();
        Path directory = directories.of(assignment);
        if (!group.persistent()) {
            FileOperations.deleteTree(directory);
        }
        Files.createDirectories(directory);
        crossplay.restore(assignment, directory);
        templates.install(group, directory);

        Artifact artifact = artifact(group, directory);
        ServiceConfigurator configurator = configurators.get(group.software());
        PreparationContext context =
                new PreparationContext(
                        assignment, directory, listen, artifact.file(), bedrockListen);
        configurator.configure(context);
        clientVersions.install(context);
        boolean bedrock = bedrockListen != null && crossplay.install(context);

        List<String> command = new ArrayList<>();
        command.add(javaRuntimes.find(artifact.javaMinimum(), group.jvm().javaPath()).toString());
        command.addAll(JvmArguments.build(group, artifact.jvmFlags()));
        String warmUpKey = "";
        if (group.software().isPaperBased()) {
            String jarName = artifact.file().getFileName().toString().replace(".jar", "");
            Path shared = directories.sharedLibraries(jarName);
            Files.createDirectories(shared);
            command.add("-DbundlerRepoDir=" + shared);
            warmUpKey = shared.toString();
        }
        command.add("-jar");
        command.add(artifact.file().toAbsolutePath().toString());
        if (group.software().isPaperBased()) {
            command.add("--nogui");
        }
        return new LaunchPlan(
                command, configurator.environment(context), directory, warmUpKey, bedrock);
    }

    private Artifact artifact(GroupDefinition group, Path directory)
            throws IOException, InterruptedException {
        if (group.software() == SoftwareType.CUSTOM) {
            Path jar = FileOperations.resolveInside(directory, group.jar());
            if (!Files.isRegularFile(jar)) {
                throw new IOException(
                        group.jar() + " is missing, put it into templates/" + group.name());
            }
            return new Artifact("custom", jar, group.jvm().javaVersion(), List.of());
        }
        Path pin = directory.resolve(".quadro-version");
        String version = group.version();
        if (group.persistent() && version.equals("latest") && Files.exists(pin)) {
            version = Files.readString(pin).strip();
        }
        Artifact artifact = software.fetch(group.software(), version, group.build());
        if (group.persistent()) {
            Files.writeString(pin, artifact.version());
        }
        return artifact;
    }
}
