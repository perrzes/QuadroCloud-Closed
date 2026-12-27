# Setup

Requirements: Java 25 (Paper 26.x, Folia and Velocity 4 don't run on anything older). The first build and the
first server start need internet access, because server and plugin jars are downloaded from PaperMC, Purpur,
GeyserMC and optionally GitHub, with checksums.

`./gradlew build` produces `dist/quadrocloud.jar`. The working directory is the current folder, or whatever you
pass with `--home <folder>`.

Ports to open on the router and firewall: TCP 25565, and for Bedrock both TCP and UDP 19132.

## cloud.yml

```yaml
eula: true
console:
  color: "#FF7A1A"
node:
  name: local
  address: 127.0.0.1
  proxyAddress: ""
  maxMemory: 12000
  relays: []
controller:
  bind: 127.0.0.1:8585
edge:
  mode: embedded
  bind: 0.0.0.0:25565
  publicAddress: ""
  motd: ""
  trustedProxies: []
  hostnames: []
  bedrock:
    enabled: true
    bind: 0.0.0.0:19132
    maxSessionsPerIp: 8
```

- `node.address` is where backend servers listen. Loopback or a private address only.
- `node.proxyAddress` is the same for proxies. Empty means `address`.
- `node.maxMemory` is the memory in MB for services on this machine. `0` disables the local node.
- `node.relays` takes the VPN IP of an external edge, needed for Bedrock, for example `["10.77.0.1"]`.
- `edge.mode` is `embedded`, `external` or `off`.
- `edge.publicAddress` is your public IP or domain, used for Bedrock and the resource pack.
- `edge.motd` overrides the proxy MOTD if set.
- `edge.trustedProxies` is only needed behind another proxy that sends the PROXY protocol.
- `edge.hostnames`, for example `["play.example.net"]`, hides the server from any other address.

A `shield:` section can be added for the bot limits, see [Security](#security).

## Groups

Each file in `groups/` is one group:

```yaml
software: folia
version: latest
minClientVersion: "1.19.4"
memory: 2048
persistent: false
lobby: true
maxPlayers: 100
scaling:
  min: 1
  max: 4
  spare: 0
  startAtPercent: 75
  stopIdleSeconds: 300
jvm:
  profile: recommended
properties:
  view-distance: "8"
```

- `software` is `velocity`, `folia`, `paper`, `purpur` or `custom`.
- `version` is `latest` or a fixed one such as `"26.3"`. Static servers keep their version until you set one.
- `persistent: false` rebuilds the server from templates on every start. `true` keeps it in `services/static/`.
- `scaling.spare` keeps that many empty instances warm. A new instance starts above `startAtPercent`, and idle
  extra instances stop after `stopIdleSeconds`.
- `jvm.profile` is `recommended`, `aikar`, `zgc` or `none`.

Proxy groups have an additional section:

```yaml
proxy:
  onlineMode: true
  port: 25577
  bedrock: true
  consoles: false
```

`bedrock` installs Geyser and Floodgate, `consoles` installs MCXboxBroadcast.

Templates live in `templates/global`, `templates/global-server`, `templates/global-proxy` and
`templates/<group>`. Temporary servers are rebuilt from them on every start. Static servers only get updated
plugin jars after their first start. `deploy <service> <template>` copies a server back into a template.

Folia only pays off with many cores (around 16 and up) and players spread out, and every plugin has to support
it. Otherwise use `set <group> software paper`.

### Client versions

With `minClientVersion` set, the cloud installs ViaVersion and ViaBackwards on the group's servers. Everyone
from that version on can join, even if their game is newer than the server (Folia is often one version behind).
Older clients get a message from the proxy. Without the setting only clients matching the server version get
in, and Bedrock stops working once Geyser is ahead of the server. `lobby`, `survival` and groups made with
`create` use `1.19.4`. ViaVersion points out that 1.20.5 to 1.21.4 clients have known crash exploits.

## Console commands

```
status, groups
start <group> [amount], stop <group|service>, restart <group|service>
cmd <service> <command>, screen <service>
create <name> [software] [version] [static|temp], set <group> <setting> <value>
deploy <service> <template>, pack, db
maintenance on|off, reload, shutdown, help
shield status, shield attack on|off|auto
shield ban <ip> [minutes], shield unban <ip>, shield bans
```

`screen` follows a server console, an empty line detaches. In game there are `/hub`, `/lobby`, `/l`, and
`/cloud` for players with `quadrocloud.admin`. `quadrocloud.maintenance` lets players join during maintenance.

## Database

The cloud has its own document database in `data/database.mv`. Velocity, Folia, Paper and Purpur services get
`QUADRO_DATABASE_URL`, `QUADRO_DATABASE_TOKEN` and `QUADRO_SERVICE` in their environment. Plugins can use plain
HTTP (`Authorization: Bearer <token>`) or `de.perrzes.quadrocloud.api.database.CloudDatabase` from `cloud-api`:

```java
CloudDatabase database = CloudDatabase.fromEnvironment().orElseThrow();
database.put("coins", player.getUniqueId().toString(), "100");
database.add("coins", player.getUniqueId().toString(), 50);
database.get("coins", player.getUniqueId().toString());
```

The calls block, so keep them off the server tick.

## Bedrock, consoles and resource packs

Bedrock runs through Geyser and Floodgate on the proxy, downloaded automatically. Your own jars in
`templates/global-proxy/plugins/` take priority. Bedrock players don't need a Java account and their names start
with `.`. Set `publicAddress` in `cloud.yml`. Geyser warns that NetherNet doesn't work on a loopback address;
behind the edge that warning can be ignored.

Xbox, PlayStation and Switch don't let you enter a server address. After `set proxy consoles true` the cloud
installs MCXboxBroadcast. Sign in with a separate Microsoft account in the proxy console (`screen proxy-1`) on
first start, and console players join through that Xbox profile.

For Java players, put your pack at `packs/java.zip` or take it from ItemsAdder, Nexo or Oraxen with
`pack pull <service>`. It's sent on join over port 25565, `pack require on` makes it mandatory. Bedrock can't
read Java packs, so converted packs go into `templates/global-proxy/plugins/Geyser-Velocity/packs/` and item
mappings into `custom_mappings/`. Geyser's [Rainbow](https://geysermc.org/wiki/other/rainbow/) converter helps,
but not every custom model carries over.

According to its developers ItemsAdder does not run on Folia and isn't officially supported with Geyser. Use
Paper for those servers, check that your version supports your Minecraft version, turn off its self-hosting and
use `pack pull` instead, otherwise the backend opens a port of its own.

## Anti-crash (QuadroGuard)

Every Folia, Paper and Purpur server gets the `QuadroGuard` plugin:

- per chunk limits for entities, redstone, pistons, dispensers and explosions
- per player limits for commands, tab completion, recipe clicks, projectiles, books, signs and creative items
- a watchdog that reports frozen regions and full memory, after which the cloud restarts the server
- a server that hasn't ticked for 90 seconds gets killed and replaced
- if the cloud process disappears, all servers shut down

Change the limits in `templates/global-server/plugins/QuadroGuard/config.yml` (after the first start the
default is in the server's `plugins/QuadroGuard/`). `/quadroguard` in game shows what was blocked. After three
crashes in ten minutes a group pauses for five minutes, `start <group>` lifts that. Crash logs are in
`logs/crashes/`.

## Security

- Backend servers and Velocity only listen on loopback or private addresses, public ones are rejected.
- Folia, Paper and Purpur servers only answer the proxy. Connecting to their port directly gets no ping, no
  error message and no join. On the same machine the port can still be opened, since the proxy uses it. It is
  not reachable from outside.
- Velocity modern forwarding with a random secret.
- RCON, query, IP logging and bStats are off.
- The whitelist is off on backend servers (Minecraft 26.x would turn it on). For a private group set
  `white-list: "true"` under `properties` and put a `whitelist.json` in the group's template.
- The edge limits connections and logins per IP and per subnet, drops broken packets, bans repeat offenders,
  throttles floods and asks for a second connection attempt in attack mode.
- With `edge.hostnames` set, scanners that only know the IP see no server (Java). Add the SRV target as well if
  you use SRV records.
- Bedrock UDP is only forwarded for addresses that used the signalling port first, and Bedrock logins need a
  real Xbox account.
- IPs or CIDR ranges in `data/blocklist.txt`, one per line, are blocked and reloaded automatically.

Bot limits, in `cloud.yml` or `edge.yml`:

```yaml
shield:
  connectionsPerSecondPerIp: 4
  connectionBurstPerIp: 12
  maxConnectionsPerIp: 5
  connectionsPerSecondPerSubnet: 40
  loginsPerMinutePerIp: 15
  namesPerIp: 6
  maxConnections: 10000
  maxNewConnectionsPerSecond: 500
  clientKilobytesPerSecond: 512
  banSeconds: 600
  blockedNames: []
  allow: []
  block: []
```

Addresses in `allow` are never limited, which is useful for monitoring.

### Hiding your IP with an external edge

Software on your own machine can't stop a volumetric DDoS, the line is full before it gets there. For that you
need an edge server at a host with DDoS protection.

1. `java -jar dist/quadrocloud.jar wireguard <public IP of the edge>`
2. Copy `wireguard/origin.conf` to the cloud machine and `edge-1.conf` to the edge, each as `wg0.conf`.
3. In `cloud.yml` set `edge.mode: external`, `edge.publicAddress` to the edge's domain,
   `node.proxyAddress: 10.77.0.2` and `node.relays: ["10.77.0.1"]`. Leave `node.address` at `127.0.0.1`.
4. On the edge run `java -jar quadrocloud.jar edge`, with `upstreams: ["10.77.0.2:25577"]` in `edge.yml`, or
   `controller` and `token` (the content of `data/secrets/edge.token`).
5. Point DNS at the edge only.

The IP can still leak through old DNS records (change it after moving), a website or mail on the same machine,
or outgoing plugin traffic such as webhooks, updaters and Votifier.

### Firewall

`java -jar dist/quadrocloud.jar firewall` writes `firewall/` with nftables, sysctl and PowerShell scripts. Read
them before running them. They only allow SSH on port 22, and `apply.sh` rolls back after 60 seconds unless you
confirm.

## More machines

Run `java -jar quadrocloud.jar node` and put the controller address and the content of
`data/secrets/node.token` into `node.yml`. The API is plain HTTP, so connect controller and nodes only over a
LAN or VPN, and set `controller.bind` and each `node.address` to private addresses.

## Code layout

- `cloud-api`: shared types and the database client
- `cloud-common`: console, config, network and protocol helpers
- `cloud-controller`: groups, scaling, API, database, console commands
- `cloud-node`: downloads, preparing, starting and watching servers
- `cloud-shield`: the edge
- `cloud-velocity`: proxy plugin
- `cloud-guard`: QuadroGuard
- `cloud-launcher`: entry point, setup, WireGuard and firewall scripts

## Missing

No captcha, limbo world or VPN detection, no web interface, no permission, sign or NPC modules, and only one
controller.
