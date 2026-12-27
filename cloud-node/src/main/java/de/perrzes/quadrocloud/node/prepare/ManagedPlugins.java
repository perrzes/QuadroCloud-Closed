package de.perrzes.quadrocloud.node.prepare;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.node.software.PluginRepository;
import de.perrzes.quadrocloud.node.software.PluginRepository.Plugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

@Singleton
public final class ManagedPlugins {
    private static final String LIST = ".quadro-managed";

    private final PluginRepository repository;

    @Inject
    ManagedPlugins(PluginRepository repository) {
        this.repository = repository;
    }

    public void provide(Path folder, String marker, Plugin plugin)
            throws IOException, InterruptedException {
        Files.createDirectories(folder);
        Set<String> managed = managed(folder);
        List<String> present = jars(folder, marker);
        if (present.stream().anyMatch(name -> !managed.contains(name))) {
            remove(folder, present, managed);
        } else {
            Files.copy(
                    repository.fetch(plugin),
                    folder.resolve(plugin.file()),
                    StandardCopyOption.REPLACE_EXISTING);
            managed.add(plugin.file());
        }
        save(folder, managed);
    }

    public void withdraw(Path folder, String marker) throws IOException {
        if (!Files.exists(folder.resolve(LIST))) {
            return;
        }
        Set<String> managed = managed(folder);
        remove(folder, jars(folder, marker), managed);
        save(folder, managed);
    }

    private static Set<String> managed(Path folder) throws IOException {
        Path list = folder.resolve(LIST);
        Set<String> managed = new LinkedHashSet<>();
        if (Files.exists(list)) {
            managed.addAll(Files.readAllLines(list, StandardCharsets.UTF_8));
        }
        return managed;
    }

    private static List<String> jars(Path folder, String marker) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString())
                    .filter(name -> name.toLowerCase(Locale.ROOT).contains(marker))
                    .filter(name -> name.endsWith(".jar"))
                    .toList();
        }
    }

    private static void remove(Path folder, List<String> names, Set<String> managed)
            throws IOException {
        for (String name : names) {
            if (managed.remove(name)) {
                Files.deleteIfExists(folder.resolve(name));
            }
        }
    }

    private static void save(Path folder, Set<String> managed) throws IOException {
        Files.write(folder.resolve(LIST), new ArrayList<>(managed), StandardCharsets.UTF_8);
    }
}
