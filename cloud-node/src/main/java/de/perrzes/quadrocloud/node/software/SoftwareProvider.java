package de.perrzes.quadrocloud.node.software;

import java.io.IOException;

public interface SoftwareProvider {
    SoftwareRelease resolve(String version, String build) throws IOException, InterruptedException;
}
