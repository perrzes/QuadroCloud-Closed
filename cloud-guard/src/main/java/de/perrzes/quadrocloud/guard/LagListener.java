package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;

public final class LagListener implements Listener {

    private enum Category {
        MINECARTS,
        BOATS,
        ARMOR_STANDS,
        HANGING,
        PROJECTILES,
        EXPERIENCE_ORBS,
        FALLING_BLOCKS,
        PRIMED_TNT,
        VILLAGERS,
        MONSTERS,
        ANIMALS
    }

    private final GuardSettings settings;
    private final Rates rates;
    private final Incidents incidents;

    @Inject
    LagListener(GuardSettings settings, Rates rates, Incidents incidents) {
        this.settings = settings;
        this.rates = rates;
        this.incidents = incidents;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRedstone(BlockRedstoneEvent event) {
        if (event.getNewCurrent() == event.getOldCurrent()) {
            return;
        }
        Block block = event.getBlock();
        if (!rates.allow(block, Incidents.Kind.REDSTONE, settings.chunks().redstoneUpdates())) {
            event.setNewCurrent(event.getOldCurrent());
            incidents.record(Incidents.Kind.REDSTONE, chunkOf(block.getLocation()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        limit(event, event.getBlock(), Incidents.Kind.PISTONS, settings.chunks().pistonMoves());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        limit(event, event.getBlock(), Incidents.Kind.PISTONS, settings.chunks().pistonMoves());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        limit(event, event.getBlock(), Incidents.Kind.DISPENSERS, settings.chunks().dispenses());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplosion(ExplosionPrimeEvent event) {
        limit(
                event,
                event.getEntity().getLocation().getBlock(),
                Incidents.Kind.EXPLOSIONS,
                settings.chunks().explosions());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        if (event instanceof CreatureSpawnEvent creature
                && (creature.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM
                        || creature.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND)) {
            return;
        }
        check(event, event.getEntity(), event.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectile(ProjectileLaunchEvent event) {
        check(event, event.getEntity(), event.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicle(VehicleCreateEvent event) {
        check(event, event.getVehicle(), event.getVehicle().getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(EntityPlaceEvent event) {
        check(event, event.getEntity(), event.getEntity().getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHang(HangingPlaceEvent event) {
        check(event, event.getEntity(), event.getEntity().getLocation());
    }

    private void limit(Cancellable event, Block block, Incidents.Kind kind, int limit) {
        if (!rates.allow(block, kind, limit)) {
            event.setCancelled(true);
            incidents.record(kind, chunkOf(block.getLocation()));
        }
    }

    private void check(Cancellable event, Entity entity, Location location) {
        Category category = categorize(entity);
        if (category == null) {
            return;
        }
        int limit = limitOf(category);
        if (limit <= 0) {
            return;
        }
        Chunk chunk = location.getChunk();
        int present = 0;
        for (Entity other : chunk.getEntities()) {
            if (other != entity && categorize(other) == category && ++present >= limit) {
                event.setCancelled(true);
                incidents.record(Incidents.Kind.ENTITIES, chunkOf(location));
                return;
            }
        }
    }

    private int limitOf(Category category) {
        GuardSettings.Entities limits = settings.entities();
        return switch (category) {
            case MINECARTS -> limits.minecarts();
            case BOATS -> limits.boats();
            case ARMOR_STANDS -> limits.armorStands();
            case HANGING -> limits.hanging();
            case PROJECTILES -> limits.projectiles();
            case EXPERIENCE_ORBS -> limits.experienceOrbs();
            case FALLING_BLOCKS -> limits.fallingBlocks();
            case PRIMED_TNT -> limits.primedTnt();
            case VILLAGERS -> limits.villagers();
            case MONSTERS -> limits.monsters();
            case ANIMALS -> limits.animals();
        };
    }

    private static Category categorize(Entity entity) {
        return switch (entity) {
            case Minecart ignored -> Category.MINECARTS;
            case Boat ignored -> Category.BOATS;
            case ArmorStand ignored -> Category.ARMOR_STANDS;
            case Hanging ignored -> Category.HANGING;
            case Projectile ignored -> Category.PROJECTILES;
            case ExperienceOrb ignored -> Category.EXPERIENCE_ORBS;
            case FallingBlock ignored -> Category.FALLING_BLOCKS;
            case TNTPrimed ignored -> Category.PRIMED_TNT;
            case AbstractVillager ignored -> Category.VILLAGERS;
            case Enemy ignored -> Category.MONSTERS;
            case Animals ignored -> Category.ANIMALS;
            default -> null;
        };
    }

    private static String chunkOf(Location location) {
        return location.getWorld().getName()
                + " chunk "
                + (location.getBlockX() >> 4)
                + " "
                + (location.getBlockZ() >> 4);
    }
}
