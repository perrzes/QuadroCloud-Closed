package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Singleton
final class HostnameFilter {
    private final Set<String> hostnames;

    @Inject
    HostnameFilter(EdgeSettings settings) {
        this.hostnames =
                settings.hostnames().stream()
                        .map(HostnameFilter::normalize)
                        .collect(Collectors.toUnmodifiableSet());
    }

    boolean accepts(String address) {
        return hostnames.isEmpty() || hostnames.contains(normalize(address));
    }

    private static String normalize(String address) {
        int marker = address.indexOf('\0');
        String host = marker < 0 ? address : address.substring(0, marker);
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host.toLowerCase(Locale.ROOT);
    }
}
