package de.perrzes.quadrocloud.node.software;

import java.nio.file.Path;
import java.util.List;

public record Artifact(String version, Path file, int javaMinimum, List<String> jvmFlags) {}
