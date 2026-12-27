package de.perrzes.quadrocloud.api.cluster;

import de.perrzes.quadrocloud.api.group.GroupDefinition;

public record ServiceAssignment(
        String id,
        GroupDefinition group,
        long generation,
        String forwardingSecret,
        String proxyToken,
        String databaseToken,
        String controllerUrl,
        boolean proxyOnlineMode,
        boolean behindEdge,
        boolean eulaAccepted,
        BedrockSetup bedrock) {
    public ServiceAssignment {
        bedrock = bedrock == null ? BedrockSetup.DISABLED : bedrock;
    }
}
