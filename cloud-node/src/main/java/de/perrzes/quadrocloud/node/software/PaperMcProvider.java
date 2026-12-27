package de.perrzes.quadrocloud.node.software;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PaperMcProvider implements SoftwareProvider {
    private static final Logger LOGGER = LoggerFactory.getLogger(PaperMcProvider.class);
    private static final String BASE = "https://fill.papermc.io/v3/projects/";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]+");
    private static final int CANDIDATES = 8;

    private record Project(Map<String, List<String>> versions) {}

    private record VersionResponse(Version version) {}

    private record Version(Java java) {}

    private record Java(Minimum version, Flags flags) {}

    private record Minimum(int minimum) {}

    private record Flags(List<String> recommended) {}

    private record Build(int id, String channel, Map<String, Download> downloads) {}

    private record Download(String name, String url, Checksums checksums) {}

    private record Checksums(String sha256) {}

    record Requirements(int javaMinimum, List<String> jvmFlags) {}

    private final String project;
    private final ApiClient client;

    public PaperMcProvider(String project, ApiClient client) {
        this.project = project;
        this.client = client;
    }

    @Override
    public SoftwareRelease resolve(String version, String build)
            throws IOException, InterruptedException {
        String resolved = version.equals("latest") ? latestStable() : safe(version);
        Requirements requirements = requirements(resolved);
        Build info = build(resolved, build.isEmpty() ? "latest" : safe(build));
        Download download = info.downloads().get("server:default");
        if (download == null) {
            throw new IOException("No server download for " + project + " " + resolved);
        }
        return new SoftwareRelease(
                resolved,
                download.name(),
                download.url(),
                "SHA-256",
                download.checksums().sha256(),
                requirements.javaMinimum(),
                requirements.jvmFlags());
    }

    Requirements requirements(String version) throws IOException, InterruptedException {
        VersionResponse response =
                client.get(BASE + project + "/versions/" + safe(version), VersionResponse.class);
        Java java = response.version() == null ? null : response.version().java();
        if (java == null || java.version() == null) {
            throw new IOException("No Java requirement for " + project + " " + version);
        }
        List<String> flags =
                java.flags() == null || java.flags().recommended() == null
                        ? List.of()
                        : java.flags().recommended();
        return new Requirements(java.version().minimum(), flags);
    }

    private String latestStable() throws IOException, InterruptedException {
        List<String> versions =
                client.get(BASE + project, Project.class).versions().values().stream()
                        .flatMap(List::stream)
                        .filter(version -> !version.contains("-"))
                        .toList();
        if (versions.isEmpty()) {
            throw new IOException("No versions published for " + project);
        }
        for (String candidate : versions.subList(0, Math.min(CANDIDATES, versions.size()))) {
            try {
                String channel = build(candidate, "latest").channel();
                if ("STABLE".equals(channel) || "RECOMMENDED".equals(channel)) {
                    return candidate;
                }
            } catch (IOException e) {
                LOGGER.warn("{} {} has no builds: {}", project, candidate, e.getMessage());
            }
        }
        return versions.get(0);
    }

    private Build build(String version, String build) throws IOException, InterruptedException {
        return client.get(
                BASE + project + "/versions/" + version + "/builds/" + build, Build.class);
    }

    private static String safe(String value) throws IOException {
        if (!SAFE.matcher(value).matches()) {
            throw new IOException("Invalid version: " + value);
        }
        return value;
    }
}
