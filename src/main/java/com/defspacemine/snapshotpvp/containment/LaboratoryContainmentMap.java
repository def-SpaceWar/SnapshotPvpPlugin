package com.defspacemine.snapshotpvp.containment;

import com.defspacemine.snapshotpvp.map.GameMapUtil;
import com.sk89q.worldedit.math.BlockVector3;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class LaboratoryContainmentMap implements ContainmentMap {

    static final String SOURCE_WORLD = "containment_laboratory";
    static final BlockVector3 WORLD_MIN = BlockVector3.at(-6, 45, -77);
    static final BlockVector3 WORLD_MAX = BlockVector3.at(83, 89, 6);
    private final Set<UUID> ventCrawlers = new HashSet<>();
    private final Set<UUID> ventSpeedPlayers = new HashSet<>();
    private final Map<UUID, Block> crawlBarriers = new HashMap<>();
    private final Map<UUID, Boolean> jumpingPlayers = new HashMap<>();

    @Override
    public String id() {
        return "laboratory";
    }

    @Override
    public ContainmentMapBounds bounds() {
        return new ContainmentMapBounds(WORLD_MIN, WORLD_MAX);
    }

    @Override
    public Map<
        ContainmentTaskPool,
        List<Supplier<? extends ContainmentTask>>
    > taskPools() {
        return Map.of(
            ContainmentTaskPool.forAlignment(ContainmentAlignment.SCIENTIST),
            List.of(
                FlyingPigsTask::new,
                AIResearchTrainingTask::new,
                BiosludgeWasteCleanupTask::new,
                PassiveExperimentTask::new,
                ScientificBotanyTask::new
            ),
            ContainmentTaskPool.forAlignment(ContainmentAlignment.INFECTED),
            List.of(LightsOutTask::new)
        );
    }

    @Override
    public void copyTo(World targetWorld) {
        World sourceWorld = getSourceWorld();
        copyBlocksTo(sourceWorld, targetWorld);
        setMapWorldSpawn(sourceWorld, targetWorld);
    }

    public World getSourceWorld() {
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
        return sourceWorld;
    }

    public void copyBlocksTo(World sourceWorld, World targetWorld) {
        GameMapUtil.cloneMap(
            sourceWorld,
            WORLD_MIN,
            WORLD_MAX,
            targetWorld,
            WORLD_MIN
        );
    }

    public void setMapWorldSpawn(World sourceWorld, World targetWorld) {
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
        return floor == Material.DIAMOND_BLOCK;
    }

    @Override
    public boolean isCrawling(Player player) {
        return ventCrawlers.contains(player.getUniqueId());
    }

    @Override
    public void onJumpInput(Player player, boolean jumping) {
        UUID playerId = player.getUniqueId();
        if (!ventCrawlers.contains(playerId)) return;

        if (jumping) {
            jumpingPlayers.put(playerId, true);
            restoreCrawlBarrier(player);
        } else if (Boolean.TRUE.equals(jumpingPlayers.get(playerId))) {
            if (player.isOnGround()) jumpingPlayers.remove(playerId);
            else jumpingPlayers.put(playerId, false);
        }
    }

    @Override
    public void stopCrawling(Player player) {
        UUID playerId = player.getUniqueId();
        if (!ventCrawlers.remove(playerId)) return;
        jumpingPlayers.remove(playerId);
        player.setSwimming(false);
        restoreCrawlBarrier(player);
        removeVentSpeed(player);
    }

    @Override
    public void onTick(World mapWorld) {
        for (Player player : mapWorld.getPlayers()) {
            UUID playerId = player.getUniqueId();
            boolean onVent = isCrawlVent(player.getLocation());
            if (!onVent) {
                if (ventCrawlers.contains(playerId)) stopCrawling(player);
            }
            if (onVent) ventCrawlers.add(playerId);

            if (ventCrawlers.contains(playerId)) {
                player.setSwimming(true);
                updateJumpState(player);
                if (jumpingPlayers.containsKey(playerId)) {
                    restoreCrawlBarrier(player);
                } else {
                    updateCrawlBarrier(player);
                }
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
                    crawlBarriers.remove(playerId);
                    jumpingPlayers.remove(playerId);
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
                jumpingPlayers.remove(playerId);
            }
        }
    }

    private void removeVentSpeed(Player player) {
        if (!ventSpeedPlayers.remove(player.getUniqueId())) return;
        PotionEffect speed = player.getPotionEffect(PotionEffectType.SPEED);
        if (speed != null && speed.getAmplifier() == 19) {
            player.removePotionEffect(PotionEffectType.SPEED);
        }
    }

    private void updateCrawlBarrier(Player player) {
        UUID playerId = player.getUniqueId();
        Block barrier = player
            .getLocation()
            .getBlock()
            .getRelative(BlockFace.UP);
        if (!barrier.isPassable()) {
            restoreCrawlBarrier(player);
            return;
        }

        Block previousBarrier = crawlBarriers.get(playerId);
        if (barrier.equals(previousBarrier)) return;
        restoreCrawlBarrier(player);
        player.sendBlockChange(
            barrier.getLocation(),
            Material.BARRIER.createBlockData()
        );
        crawlBarriers.put(playerId, barrier);
    }

    private void updateJumpState(Player player) {
        UUID playerId = player.getUniqueId();
        Boolean waitingForJump = jumpingPlayers.get(playerId);
        if (waitingForJump == null) return;
        if (!player.isOnGround()) {
            jumpingPlayers.put(playerId, false);
        } else if (!waitingForJump) {
            jumpingPlayers.remove(playerId);
        }
    }

    private void restoreCrawlBarrier(Player player) {
        Block barrier = crawlBarriers.remove(player.getUniqueId());
        if (barrier == null || !player.getWorld().equals(barrier.getWorld())) {
            return;
        }
        player.sendBlockChange(barrier.getLocation(), barrier.getBlockData());
    }
}
