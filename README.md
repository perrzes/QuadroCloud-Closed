<p align="center">
  <img src="docs/assets/banner.png" alt="QuadroCloud" width="720">
</p>

# QuadroCloud

I started this about two years ago for my own Minecraft projects. I don't do Minecraft projects anymore, so I
stopped using it and I'm not working on it. The code stays here for reference.

It's a small cloud system, roughly in the spirit of CloudNet: one jar starts a Velocity proxy and your Folia or
Paper servers, keeps them running and gives you a console to manage them.

![QuadroCloud console](docs/assets/console.png)

## What it does

- Server groups with templates, temporary or static, scaled by player count
- Folia, Paper, Purpur or your own jar, with the version set per group
- Its own edge in front of the proxy with rate limits and a bot filter
- Backend servers only answer the proxy
- Java and Bedrock players on the same network through Geyser and Floodgate
- A plugin on every server that limits lag machines, plus restarts for hung servers
- A small built-in database that plugins can use

![How it fits together](docs/assets/architecture.png)

## Running it

You need Java 25.

```bash
./gradlew build
scripts/start.sh
```

On Windows that's `.\gradlew.bat build` and `scripts\start.ps1`. The first start creates `cloud.yml` and the
`groups/` folder. Java players connect on port 25565, Bedrock players on 19132. `eula: true` is set by default,
so by running it you accept the [Minecraft EULA](https://aka.ms/MinecraftEULA).

Config, commands, Bedrock, security and multi-server setups are described in [docs/setup.md](docs/setup.md).

## State of the project

Tested on Windows only, with homemade test clients for 1.19.4, 26.3 and 26.4.1. Never tested: Linux, the real
game client, real Bedrock devices or consoles, more than one machine, and how it holds up under load or an
actual attack. Keep that in mind before putting it in front of real players.

Minecraft is a trademark of Mojang. This project has nothing to do with Mojang or Microsoft.
