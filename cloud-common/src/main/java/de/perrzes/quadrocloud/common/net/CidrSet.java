package de.perrzes.quadrocloud.common.net;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

public final class CidrSet {
    private final TreeMap<BigInteger, BigInteger> ipv4 = new TreeMap<>();
    private final TreeMap<BigInteger, BigInteger> ipv6 = new TreeMap<>();

    public static CidrSet of(Collection<String> ranges) {
        CidrSet set = new CidrSet();
        ranges.forEach(set::add);
        return set;
    }

    public synchronized void add(String cidr) {
        String[] parts = cidr.strip().split("/", 2);
        InetAddress address;
        try {
            address = NetworkAddresses.literal(parts[0]);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Invalid IP range: " + cidr, e);
        }
        int bits = address.getAddress().length * 8;
        int prefix = parts.length == 2 ? Integer.parseInt(parts[1].strip()) : bits;
        if (prefix < 0 || prefix > bits) {
            throw new IllegalArgumentException("Invalid IP range: " + cidr);
        }
        BigInteger hostMask = BigInteger.ONE.shiftLeft(bits - prefix).subtract(BigInteger.ONE);
        BigInteger start = new BigInteger(1, address.getAddress()).andNot(hostMask);
        merge(bits == 32 ? ipv4 : ipv6, start, start.or(hostMask));
    }

    public synchronized boolean contains(InetAddress address) {
        TreeMap<BigInteger, BigInteger> ranges = address.getAddress().length == 4 ? ipv4 : ipv6;
        if (ranges.isEmpty()) {
            return false;
        }
        BigInteger value = new BigInteger(1, address.getAddress());
        Map.Entry<BigInteger, BigInteger> entry = ranges.floorEntry(value);
        return entry != null && value.compareTo(entry.getValue()) <= 0;
    }

    public synchronized int size() {
        return ipv4.size() + ipv6.size();
    }

    public int load(Path file) throws IOException {
        if (!Files.exists(file)) {
            return 0;
        }
        int invalid = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            int comment = line.indexOf('#');
            String entry = (comment < 0 ? line : line.substring(0, comment)).strip();
            if (entry.isEmpty()) {
                continue;
            }
            try {
                add(entry);
            } catch (IllegalArgumentException e) {
                invalid++;
            }
        }
        return invalid;
    }

    private static void merge(
            TreeMap<BigInteger, BigInteger> ranges, BigInteger start, BigInteger end) {
        Map.Entry<BigInteger, BigInteger> before = ranges.floorEntry(start);
        if (before != null && before.getValue().add(BigInteger.ONE).compareTo(start) >= 0) {
            start = before.getKey();
            end = end.max(before.getValue());
        }
        Map.Entry<BigInteger, BigInteger> next = ranges.ceilingEntry(start);
        while (next != null && next.getKey().compareTo(end.add(BigInteger.ONE)) <= 0) {
            end = end.max(next.getValue());
            ranges.remove(next.getKey());
            next = ranges.ceilingEntry(start);
        }
        ranges.put(start, end);
    }
}
