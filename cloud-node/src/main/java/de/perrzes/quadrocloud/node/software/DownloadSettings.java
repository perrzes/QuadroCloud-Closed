package de.perrzes.quadrocloud.node.software;

public record DownloadSettings(String userAgent) {
    public static DownloadSettings defaults() {
        return new DownloadSettings("minecraft-cloud/1.0");
    }
}
