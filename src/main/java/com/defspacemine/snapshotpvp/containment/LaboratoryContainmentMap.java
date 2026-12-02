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
import org.bukkit.entity.Pose;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class LaboratoryContainmentMap implements ContainmentMap {

    private static final String SOURCE_WORLD = "containment_laboratory";
    private static final BlockVector3 WORLD_MIN = BlockVector3.at(-6, 45, -77);
    private static final BlockVector3 WORLD_MAX = BlockVector3.at(83, 89, 6);
    private final Set<UUID> ventSpeedPlayers = new HashSet<>();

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
    public void onTick(World mapWorld) {
        for (Player player : mapWorld.getPlayers()) {
            boolean onVent = player
                .getLocation()
                .getBlock()
                .getRelative(BlockFace.DOWN)
                .getType() == Material.DIAMOND_BLOCK;
            boolean hasVentSpeed = ventSpeedPlayers.contains(
                player.getUniqueId()
            );
            if (onVent) {
                player.setSwimming(true);
                player.setPose(Pose.SWIMMING, true);
            } else if (hasVentSpeed) {
                player.unsetFixedPose();
            }

            if (onVent || (hasVentSpeed && player.getPose() == Pose.SWIMMING)) {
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
                ventSpeedPlayers.add(player.getUniqueId());
            } else {
                removeVentSpeed(player);
            }
        }

        for (UUID playerId : Set.copyOf(ventSpeedPlayers)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !player.getWorld().equals(mapWorld)) {
                if (player != null) removeVentSpeed(player);
                else ventSpeedPlayers.remove(playerId);
            }
        }
    }

    @Override
    public void clearEffects() {
        for (UUID playerId : Set.copyOf(ventSpeedPlayers)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                removeVentSpeed(player);
                player.unsetFixedPose();
                player.setSwimming(false);
            } else {
                ventSpeedPlayers.remove(playerId);
            }
        }
    }

    private void removeVentSpeed(Player player) {
        if (ventSpeedPlayers.remove(player.getUniqueId())) {
            player.removePotionEffect(PotionEffectType.SPEED);
        }
    }
}
