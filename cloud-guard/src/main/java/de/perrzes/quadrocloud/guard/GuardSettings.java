package de.perrzes.quadrocloud.guard;

import org.bukkit.configuration.file.FileConfiguration;

public record GuardSettings(Entities entities, Chunks chunks, Players players, Health health) {

    public record Entities(
            int minecarts,
            int boats,
            int armorStands,
            int hanging,
            int projectiles,
            int experienceOrbs,
            int fallingBlocks,
            int primedTnt,
            int monsters,
            int animals,
            int villagers) {}

    public record Chunks(int redstoneUpdates, int pistonMoves, int dispenses, int explosions) {}

    public record Players(
            int commandsPerSecond,
            int commandLength,
            int tabCompletesPerSecond,
            int recipeClicksPerSecond,
            int projectilesPerSecond,
            int bookPages,
            int bookPageLength,
            int bookBytes,
            int signLineLength,
            int creativeItemBytes) {}

    public record Health(
            int stalledRegionWarnSeconds,
            int stalledRegionRestartSeconds,
            int restartAtMemoryPercent,
            int warnBelowRegionTps) {}

    static GuardSettings read(FileConfiguration config) {
        return new GuardSettings(
                new Entities(
                        config.getInt("entitiesPerChunk.minecarts", 24),
                        config.getInt("entitiesPerChunk.boats", 24),
                        config.getInt("entitiesPerChunk.armorStands", 64),
                        config.getInt("entitiesPerChunk.hanging", 128),
                        config.getInt("entitiesPerChunk.projectiles", 96),
                        config.getInt("entitiesPerChunk.experienceOrbs", 64),
                        config.getInt("entitiesPerChunk.fallingBlocks", 128),
                        config.getInt("entitiesPerChunk.primedTnt", 128),
                        config.getInt("entitiesPerChunk.monsters", 96),
                        config.getInt("entitiesPerChunk.animals", 128),
                        config.getInt("entitiesPerChunk.villagers", 64)),
                new Chunks(
                        config.getInt("perChunkPerSecond.redstoneUpdates", 8000),
                        config.getInt("perChunkPerSecond.pistonMoves", 300),
                        config.getInt("perChunkPerSecond.dispenses", 300),
                        config.getInt("perChunkPerSecond.explosions", 100)),
                new Players(
                        config.getInt("players.commandsPerSecond", 8),
                        config.getInt("players.commandLength", 2048),
                        config.getInt("players.tabCompletesPerSecond", 25),
                        config.getInt("players.recipeClicksPerSecond", 20),
                        config.getInt("players.projectilesPerSecond", 30),
                        config.getInt("players.bookPages", 100),
                        config.getInt("players.bookPageLength", 1024),
                        config.getInt("players.bookBytes", 32_768),
                        config.getInt("players.signLineLength", 384),
                        config.getInt("players.creativeItemBytes", 65_536)),
                new Health(
                        config.getInt("health.stalledRegionWarnSeconds", 20),
                        config.getInt("health.stalledRegionRestartSeconds", 120),
                        config.getInt("health.restartAtMemoryPercent", 97),
                        config.getInt("health.warnBelowRegionTps", 12)));
    }
}
