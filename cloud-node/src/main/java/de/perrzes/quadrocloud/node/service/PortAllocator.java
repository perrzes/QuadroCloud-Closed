package de.perrzes.quadrocloud.node.service;

import com.google.inject.Singleton;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.HashSet;
import java.util.Set;

@Singleton
public final class PortAllocator {
    private static final int SEARCH_RANGE = 1000;

    private final Set<Integer> reserved = new HashSet<>();

    synchronized InetSocketAddress allocate(String host, int firstPort) throws IOException {
        return allocate(host, firstPort, false);
    }

    synchronized InetSocketAddress allocate(String host, int firstPort, boolean datagramToo)
            throws IOException {
        int last = Math.min(65_535, firstPort + SEARCH_RANGE);
        for (int port = firstPort; port <= last; port++) {
            if (!reserved.contains(port)
                    && isFree(host, port)
                    && (!datagramToo || isDatagramFree(host, port))) {
                reserved.add(port);
                return new InetSocketAddress(host, port);
            }
        }
        throw new IOException("No free port from " + firstPort + " on " + host);
    }

    synchronized void release(int port) {
        reserved.remove(port);
    }

    private static boolean isFree(String host, int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.bind(new InetSocketAddress(host, port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isDatagramFree(String host, int port) {
        try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress(host, port))) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
