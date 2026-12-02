package com.defspacemine.snapshotpvp.containment;

import com.defspacemine.snapshotpvp.map.GameMapUtil;
import com.sk89q.worldedit.math.BlockVector3;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class LaboratoryContainmentMap implements ContainmentMap {

    private static final String SOURCE_WORLD = "containment_laboratory";
    private static final BlockVector3 WORLD_MIN = BlockVector3.at(-6, 45, -77);
    private static final BlockVector3 WORLD_MAX = BlockVector3.at(83, 89, 6);
    private final Set<UUID> ventCrawlers = new HashSet<>();
    private final Set<UUID> ventSpeedPlayers = new HashSet<>();
    private final Set<UUID> stoppedOnVent = new HashSet<>();

    @Override
    public String id() {
        return "laboratory";
    }

    @Override
    public void copyTo(World targetWorld) {
        World sourceWorld = Bukkit.getWorld(SOURCE_WORLD);
        if (sourceWorld == null) {
            Path sourceWorldPath = Bukkit
                .getWorldContainer()
                .toPath()
                .resolve(SOURCE_WORLD);
            if (!Files.isDirectory(sourceWorldPath)) {
                throw new IllegalStateException(
                    "Containment map source world does not exist: " +
                        SOURCE_WORLD
                );
            }
            sourceWorld = Bukkit.createWorld(new WorldCreator(SOURCE_WORLD));
            if (sourceWorld == null) {
                throw new IllegalStateException(
                    "Could not load Containment map source world: " +
                        SOURCE_WORLD
                );
            }
        }

        GameMapUtil.cloneMap(
            sourceWorld,
            WORLD_MIN,
            WORLD_MAX,
            targetWorld,
            WORLD_MIN
        );
        Location sourceSpawn = sourceWorld.getSpawnLocation();
        targetWorld.setSpawnLocation(
            new Location(
                targetWorld,
                sourceSpawn.getX(),
                sourceSpawn.getY(),
                sourceSpawn.getZ(),
                sourceSpawn.getYaw(),
                sourceSpawn.getPitch()
            )
        );
    }

    @Override
    public void removeFrom(World mapWorld) {
        GameMapUtil.removeMap(WORLD_MIN, WORLD_MAX, mapWorld, WORLD_MIN);
    }

    @Override
    public Location meetingRoomSpawn(World mapWorld) {
        return new Location(mapWorld, 35, 63, -4);
    }

    @Override
    public void openMeetingRoom(World mapWorld) {
        setMeetingRoomBarrier(mapWorld, Material.AIR);
    }

    @Override
    public void closeMeetingRoom(World mapWorld) {
        setMeetingRoomBarrier(mapWorld, Material.BLACK_STAINED_GLASS_PANE);
    }

    private void setMeetingRoomBarrier(World mapWorld, Material material) {
        for (int y = 62; y <= 64; y++) {
            mapWorld.getBlockAt(30, y, -11).setType(material, true);
        }
    }

    @Override
    public boolean isCrawlVent(Location location) {
        Material floor = location
            .getBlock()
            .getRelative(BlockFace.DOWN)
            .getType();
        return floor == Material.DIAMOND_BLOCK || floor == Material.SMOOTH_QUARTZ;
    }

    @Override
    public boolean isCrawling(Player player) {
        return ventCrawlers.contains(player.getUniqueId());
    }

    @Override
    public void stopCrawling(Player player) {
        UUID playerId = player.getUniqueId();
        if (!ventCrawlers.remove(playerId)) return;
        if (isCrawlVent(player.getLocation())) stoppedOnVent.add(playerId);
        player.setSwimming(false);
        removeVentSpeed(player);
    }

    @Override
    public void onTick(World mapWorld) {
        for (Player player : mapWorld.getPlayers()) {
            UUID playerId = player.getUniqueId();
            boolean onVent = isCrawlVent(player.getLocation());
            if (!onVent) {
                stoppedOnVent.remove(playerId);
                if (ventCrawlers.contains(playerId)) stopCrawling(player);
            }
            if (onVent && !stoppedOnVent.contains(playerId)) {
                ventCrawlers.add(playerId);
            }

            if (ventCrawlers.contains(playerId)) {
                player.setSwimming(true);
                PotionEffect speed = player.getPotionEffect(
                    PotionEffectType.SPEED
                );
                if (
                    speed == null ||
                    speed.getAmplifier() != 19 ||
                    speed.getDuration() != PotionEffect.INFINITE_DURATION
                ) {
                    player.addPotionEffect(
                        new PotionEffect(
                            PotionEffectType.SPEED,
                            PotionEffect.INFINITE_DURATION,
                            19,
                            false,
                            false,
                            true
                        )
                    );
                }
                ventSpeedPlayers.add(playerId);
            } else {
                removeVentSpeed(player);
            }
        }

        for (UUID playerId : Set.copyOf(ventCrawlers)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !player.getWorld().equals(mapWorld)) {
                if (player != null) stopCrawling(player);
                else {
                    ventCrawlers.remove(playerId);
                    ventSpeedPlayers.remove(playerId);
                    stoppedOnVent.remove(playerId);
                }
            }
        }
    }

    @Override
    public void clearEffects() {
        for (UUID playerId : Set.copyOf(ventCrawlers)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                stopCrawling(player);
            } else {
                ventCrawlers.remove(playerId);
                ventSpeedPlayers.remove(playerId);
            }
        }
        stoppedOnVent.clear();
    }

    private void removeVentSpeed(Player player) {
        if (!ventSpeedPlayers.remove(player.getUniqueId())) return;
        PotionEffect speed = player.getPotionEffect(PotionEffectType.SPEED);
        if (speed != null && speed.getAmplifier() == 19) {
            player.removePotionEffect(PotionEffectType.SPEED);
        }
    }
}
