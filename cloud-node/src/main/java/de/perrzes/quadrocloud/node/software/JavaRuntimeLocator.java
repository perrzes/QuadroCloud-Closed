package de.perrzes.quadrocloud.node.software;

import com.google.inject.Singleton;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Singleton
public final class JavaRuntimeLocator {
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    public Path find(int minimum, String override) throws IOException {
        if (override != null && !override.isBlank()) {
            Path path = Path.of(override);
            Path executable = Files.isDirectory(path) ? executable(path) : path;
            if (!Files.isRegularFile(executable)) {
                throw new IOException("Java not found: " + override);
            }
            return executable;
        }
        return discover().entrySet().stream()
                .filter(entry -> entry.getValue() >= minimum)
                .min(Comparator.comparingInt(Map.Entry::getValue))
                .map(entry -> executable(entry.getKey()))
                .orElseThrow(() ->
                        new IOException(
                                "No Java "
                                        + minimum
                                        + " installation found. Install it (for example"
                                        + " Eclipse Temurin) or set jvm.javaPath."));
    }

    private static Map<Path, Integer> discover() {
        Map<Path, Integer> found = new LinkedHashMap<>();
        add(found, Path.of(System.getProperty("java.home")));
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) {
            add(found, Path.of(javaHome.replace("\"", "")));
        }
        for (Path root : roots()) {
            for (Path child : children(root)) {
                add(found, child);
                children(child).forEach(grandchild -> add(found, grandchild));
            }
        }
        return found;
    }

    private static List<Path> roots() {
        Path user = Path.of(System.getProperty("user.home"));
        List<Path> roots = new ArrayList<>();
        roots.add(user.resolve(".jdks"));
        roots.add(user.resolve(".gradle").resolve("jdks"));
        if (WINDOWS) {
            for (String vendor :
                    List.of(
                            "Eclipse Adoptium",
                            "Java",
                            "Microsoft",
                            "Amazon Corretto",
                            "Zulu",
                            "BellSoft")) {
                roots.add(Path.of("C:\\Program Files", vendor));
            }
        } else {
            roots.add(Path.of("/usr/lib/jvm"));
            roots.add(Path.of("/usr/java"));
            roots.add(Path.of("/opt/java"));
            roots.add(Path.of("/opt"));
        }
        return roots;
    }

    private static List<Path> children(Path directory) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(Files::isDirectory).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void add(Map<Path, Integer> found, Path home) {
        int major = major(home);
        if (major > 0 && Files.isRegularFile(executable(home))) {
            found.putIfAbsent(home, major);
        }
    }

    private static int major(Path home) {
        Path release = home.resolve("release");
        if (!Files.isRegularFile(release)) {
            return 0;
        }
        try {
            for (String line : Files.readAllLines(release, StandardCharsets.ISO_8859_1)) {
                if (line.startsWith("JAVA_VERSION=")) {
                    String[] parts = line.substring(13).replace("\"", "").split("[._+-]");
                    int first = Integer.parseInt(parts[0]);
                    return first == 1 && parts.length > 1 ? Integer.parseInt(parts[1]) : first;
                }
            }
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
        return 0;
    }

    private static Path executable(Path home) {
        return home.resolve("bin").resolve(WINDOWS ? "java.exe" : "java");
    }
}
