package de.perrzes.quadrocloud.common.net;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;

public final class NetworkAddresses {
    private static final Pattern IP_LITERAL =
            Pattern.compile("[0-9.]+|[0-9a-fA-F]*:[0-9a-fA-F:.]*");

    private NetworkAddresses() {}

    public static InetSocketAddress parse(String text, int defaultPort) {
        String value = text.strip();
        String host = value;
        int port = defaultPort;
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            if (end < 0) {
                throw new IllegalArgumentException("Invalid address: " + text);
            }
            host = value.substring(1, end);
            if (value.startsWith(":", end + 1)) {
                port = Integer.parseInt(value.substring(end + 2));
            }
        } else {
            int colon = value.lastIndexOf(':');
            if (colon >= 0 && value.indexOf(':') == colon) {
                host = value.substring(0, colon);
                port = Integer.parseInt(value.substring(colon + 1));
            }
        }
        InetSocketAddress address = new InetSocketAddress(host, port);
        if (address.isUnresolved()) {
            throw new IllegalArgumentException("Cannot resolve address: " + text);
        }
        return address;
    }

    public static InetAddress literal(String text) throws UnknownHostException {
        if (!IP_LITERAL.matcher(text).matches()) {
            throw new UnknownHostException("Not an IP address: " + text);
        }
        return InetAddress.getByName(text);
    }

    public static boolean isPrivate(InetAddress address) {
        if (address.isLoopbackAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (!(address instanceof Inet4Address)) {
            return (bytes[0] & 0xFE) == 0xFC;
        }
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        return first == 10
                || (first == 172 && second >= 16 && second <= 31)
                || (first == 192 && second == 168)
                || (first == 100 && second >= 64 && second <= 127);
    }

    public static InetSocketAddress requirePrivate(String setting, InetSocketAddress address) {
        if (address.getAddress() == null || !isPrivate(address.getAddress())) {
            throw new IllegalArgumentException(
                    setting
                            + " = "
                            + address.getHostString()
                            + " is not a private address. Use 127.0.0.1 or a LAN/VPN address"
                            + " (10.x, 172.16-31.x, 192.168.x, 100.64.x, fd..).");
        }
        return address;
    }

    public static Optional<InetAddress> detectOwn() {
        try {
            return NetworkInterface.networkInterfaces()
                    .filter(NetworkAddresses::usable)
                    .flatMap(NetworkInterface::inetAddresses)
                    .filter(address -> address instanceof Inet4Address)
                    .filter(address -> !address.isLoopbackAddress())
                    .filter(address -> !address.isLinkLocalAddress())
                    .min(Comparator.comparing(NetworkAddresses::isPrivate));
        } catch (SocketException e) {
            return Optional.empty();
        }
    }

    private static boolean usable(NetworkInterface device) {
        try {
            return device.isUp() && !device.isVirtual() && !device.isLoopback();
        } catch (SocketException e) {
            return false;
        }
    }

    public static String format(InetSocketAddress address) {
        String host = address.getHostString();
        return (host.contains(":") ? "[" + host + "]" : host) + ":" + address.getPort();
    }

    public static String mask(InetAddress address) {
        String text = address.getHostAddress();
        if (address instanceof Inet4Address) {
            return text.substring(0, text.lastIndexOf('.')) + ".x";
        }
        String[] parts = text.split(":");
        return parts.length < 3 ? "x::" : parts[0] + ":" + parts[1] + ":" + parts[2] + "::x";
    }
}
