package de.perrzes.quadrocloud.launcher.setup;

import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.settings.EdgeMode;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class FirewallScripts {
    private static final String TABLE =
            """
            table inet quadrocloud
            delete table inet quadrocloud

            table inet quadrocloud {
                set flood4 { type ipv4_addr; flags dynamic; timeout 1m; size 262144; }
                set flood6 { type ipv6_addr; flags dynamic; timeout 1m; size 262144; }
                set udpflood4 { type ipv4_addr; flags dynamic; timeout 1m; size 262144; }
                set udpflood6 { type ipv6_addr; flags dynamic; timeout 1m; size 262144; }

                chain input {
                    type filter hook input priority filter; policy drop;
                    iif lo accept
                    ct state established,related accept
                    ct state invalid drop
                    meta l4proto icmp limit rate 10/second accept
                    icmpv6 type { nd-neighbor-solicit, nd-neighbor-advert, nd-router-advert, packet-too-big } accept
                    meta l4proto ipv6-icmp limit rate 10/second accept
                    tcp dport 22 ct state new limit rate 30/minute burst 20 packets accept
            %s
                }
            }
            """;

    private static final String PUBLIC_EDGE =
            """
                    tcp dport %1$d ct state new add @flood4 { ip saddr limit rate over 8/second burst 30 packets } drop
                    tcp dport %1$d ct state new add @flood6 { ip6 saddr limit rate over 8/second burst 30 packets } drop
                    tcp dport %1$d accept
            """;

    private static final String PUBLIC_BEDROCK =
            """
                    udp dport %1$d ct state new add @udpflood4 { ip saddr limit rate over 20/second burst 60 packets } drop
                    udp dport %1$d ct state new add @udpflood6 { ip6 saddr limit rate over 20/second burst 60 packets } drop
                    udp dport %1$d accept
            """;

    private static final String SYSCTL =
            """
            net.ipv4.tcp_syncookies = 1
            net.ipv4.tcp_max_syn_backlog = 8192
            net.core.somaxconn = 8192
            net.core.netdev_max_backlog = 16384
            net.ipv4.tcp_synack_retries = 2
            net.ipv4.tcp_fin_timeout = 20
            net.ipv4.conf.all.rp_filter = 2
            net.ipv4.conf.all.accept_redirects = 0
            net.ipv4.conf.all.send_redirects = 0
            net.ipv4.icmp_echo_ignore_broadcasts = 1
            """;

    private static final String APPLY =
            """
            #!/usr/bin/env bash
            set -eu
            if [ $# -ne 1 ]; then
                echo "Usage: sudo ./apply.sh origin.nft  (edge.nft on an edge server)"
                exit 1
            fi
            nft -c -f "$1"
            nft -f "$1"
            echo "Rules are active. Type yes within 60 seconds to keep them."
            if read -r -t 60 answer && [ "$answer" = "yes" ]; then
                echo "Kept. To survive a reboot, include the file in /etc/nftables.conf."
            else
                nft delete table inet quadrocloud
                echo "Rolled back."
            fi
            """;

    private static final String WINDOWS =
            """
            #Requires -RunAsAdministrator
            $ErrorActionPreference = 'Stop'
            Get-NetFirewallRule -Group 'QuadroCloud' -ErrorAction SilentlyContinue | Remove-NetFirewallRule
            Set-NetFirewallProfile -All -Enabled True -DefaultInboundAction Block
            %s
            Write-Host 'Done. Backends and proxies only listen on loopback or VPN addresses.'
            """;

    private FirewallScripts() {}

    public static Path write(Path home, EdgeSettings edge) throws IOException {
        Path directory = home.resolve("firewall");
        Files.createDirectories(directory);
        int port = NetworkAddresses.parse(edge.bind(), 25565).getPort();
        int bedrock =
                edge.bedrock().enabled()
                        ? NetworkAddresses.parse(edge.bedrock().bind(), 19132).getPort()
                        : 0;
        boolean external = edge.mode() == EdgeMode.EXTERNAL;
        String publicEdge = PUBLIC_EDGE.formatted(port).stripTrailing();
        if (bedrock > 0) {
            publicEdge +=
                    "\n"
                            + PUBLIC_EDGE.formatted(bedrock)
                            + PUBLIC_BEDROCK.formatted(bedrock).stripTrailing();
        }
        String origin = external ? "        iifname \"wg*\" accept" : publicEdge;
        String edgeHost = "        udp dport 51820 accept\n" + publicEdge;

        Files.writeString(directory.resolve("origin.nft"), TABLE.formatted(origin));
        Files.writeString(directory.resolve("edge.nft"), TABLE.formatted(edgeHost));
        Files.writeString(directory.resolve("sysctl-quadrocloud.conf"), SYSCTL);
        Files.writeString(directory.resolve("apply.sh"), APPLY);
        String rule =
                external
                        ? "Write-Host 'The edge runs elsewhere, this host needs no public port.'"
                        : windowsRules(port, bedrock);
        Files.writeString(directory.resolve("windows.ps1"), WINDOWS.formatted(rule));
        return directory;
    }

    private static String windowsRules(int port, int bedrock) {
        String rules = windowsRule("Java", "TCP", port);
        if (bedrock > 0) {
            rules +=
                    "\n"
                            + windowsRule("Bedrock signaling", "TCP", bedrock)
                            + "\n"
                            + windowsRule("Bedrock", "UDP", bedrock);
        }
        return rules;
    }

    private static String windowsRule(String name, String protocol, int port) {
        return "New-NetFirewallRule -DisplayName 'QuadroCloud "
                + name
                + "' -Group 'QuadroCloud' -Direction Inbound -Protocol "
                + protocol
                + " -LocalPort "
                + port
                + " -Action Allow";
    }
}
