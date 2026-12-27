package de.perrzes.quadrocloud.node.prepare;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public record LaunchPlan(
        List<String> command,
        Map<String, String> environment,
        Path directory,
        String warmUpKey,
        boolean bedrock) {}
