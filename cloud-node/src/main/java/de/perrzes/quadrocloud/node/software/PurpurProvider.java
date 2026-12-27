package de.perrzes.quadrocloud.node.software;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

public final class PurpurProvider implements SoftwareProvider {
    private static final String BASE = "https://api.purpurmc.org/v2/purpur";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]+");

    private record Versions(List<String> versions) {}

    private record Build(String build, String md5) {}

    private final ApiClient client;
    private final PaperMcProvider paper;

    public PurpurProvider(ApiClient client) {
        this.client = client;
        this.paper = new PaperMcProvider("paper", client);
    }

    @Override
    public SoftwareRelease resolve(String version, String build)
            throws IOException, InterruptedException {
        String resolved = version.equals("latest") ? latest() : safe(version);
        String path = BASE + "/" + resolved + "/" + (build.isEmpty() ? "latest" : safe(build));
        Build info = client.get(path, Build.class);
        String id = safe(info.build());
        PaperMcProvider.Requirements requirements = paper.requirements(resolved);
        return new SoftwareRelease(
                resolved,
                "purpur-" + resolved + "-" + id + ".jar",
                BASE + "/" + resolved + "/" + id + "/download",
                "MD5",
                info.md5(),
                requirements.javaMinimum(),
                requirements.jvmFlags());
    }

    private String latest() throws IOException, InterruptedException {
        List<String> versions = client.get(BASE, Versions.class).versions();
        if (versions == null || versions.isEmpty()) {
            throw new IOException("No Purpur versions published");
        }
        return safe(versions.get(versions.size() - 1));
    }

    private static String safe(String value) throws IOException {
        if (value == null || !SAFE.matcher(value).matches()) {
            throw new IOException("Invalid version or build: " + value);
        }
        return value;
    }
}
