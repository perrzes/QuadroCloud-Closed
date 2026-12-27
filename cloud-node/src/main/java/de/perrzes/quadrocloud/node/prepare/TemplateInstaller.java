package de.perrzes.quadrocloud.node.prepare;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.node.service.ServiceDirectories;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Singleton
public final class TemplateInstaller {
    private final ServiceDirectories directories;
    private final ControllerLink controller;

    @Inject
    TemplateInstaller(ServiceDirectories directories, ControllerLink controller) {
        this.directories = directories;
        this.controller = controller;
    }

    public static List<String> templateNames(GroupDefinition group) {
        List<String> names = new ArrayList<>();
        names.add("global");
        names.add(group.isProxy() ? "global-proxy" : "global-server");
        names.add(group.name());
        names.addAll(group.templates());
        return names.stream().distinct().toList();
    }

    void install(GroupDefinition group, Path directory) throws IOException, InterruptedException {
        Path marker = directory.resolve(".quadro-initialized");
        boolean initialized = Files.exists(marker);
        for (String name : templateNames(group)) {
            Path template = directories.templates().resolve(name);
            Files.createDirectories(directories.templates());
            controller.syncTemplate(name, template);
            FileOperations.copyTree(
                    template,
                    directory,
                    relative ->
                            !initialized
                                    || (relative.startsWith("plugins")
                                            && relative.toString().endsWith(".jar")));
        }
        Files.writeString(marker, "");
    }
}
