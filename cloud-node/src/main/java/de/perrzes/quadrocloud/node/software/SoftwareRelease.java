package de.perrzes.quadrocloud.node.software;

import java.util.List;

public record SoftwareRelease(
        String version,
        String fileName,
        String url,
        String checksumAlgorithm,
        String checksum,
        int javaMinimum,
        List<String> jvmFlags) {}
