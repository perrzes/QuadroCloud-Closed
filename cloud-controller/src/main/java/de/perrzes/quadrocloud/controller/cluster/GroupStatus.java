package de.perrzes.quadrocloud.controller.cluster;

import de.perrzes.quadrocloud.api.group.GroupDefinition;

public record GroupStatus(
        GroupDefinition definition, int active, boolean stopped, boolean paused) {}
