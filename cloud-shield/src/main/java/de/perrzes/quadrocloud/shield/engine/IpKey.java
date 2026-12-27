package de.perrzes.quadrocloud.shield.engine;

import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import java.net.InetAddress;
import java.net.UnknownHostException;

public record IpKey(boolean ipv6, long bits) {
    public static IpKey of(InetAddress address) {
        byte[] bytes = address.getAddress();
        long value = 0;
        for (int i = 0; i < Math.min(8, bytes.length); i++) {
            value = (value << 8) | (bytes[i] & 0xFF);
        }
        return new IpKey(bytes.length == 16, value);
    }

    public IpKey subnet() {
        return new IpKey(ipv6, bits & (ipv6 ? ~0xFFFFL : ~0xFFL));
    }

    public static IpKey parse(String text) throws UnknownHostException {
        String value = text.strip();
        if (value.endsWith("/64")) {
            value = value.substring(0, value.length() - 3);
        }
        return of(NetworkAddresses.literal(value));
    }

    @Override
    public String toString() {
        if (!ipv6) {
            return ((bits >>> 24) & 0xFF)
                    + "."
                    + ((bits >>> 16) & 0xFF)
                    + "."
                    + ((bits >>> 8) & 0xFF)
                    + "."
                    + (bits & 0xFF);
        }
        return String.format(
                "%x:%x:%x:%x::/64",
                (bits >>> 48) & 0xFFFF,
                (bits >>> 32) & 0xFFFF,
                (bits >>> 16) & 0xFFFF,
                bits & 0xFFFF);
    }
}
