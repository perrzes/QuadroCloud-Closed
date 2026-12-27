package de.perrzes.quadrocloud.node.service;

import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;

public interface ManagedServiceFactory {
    ManagedService create(ServiceAssignment assignment);
}
