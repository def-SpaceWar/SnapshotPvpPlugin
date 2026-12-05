package com.defspacemine.snapshotpvp.containment;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.function.mask.BlockStateMask;
import com.sk89q.worldedit.function.mask.BlockTypeMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.MaskIntersection;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.world.block.BlockTypes;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Powerable;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Infected task to activate four levers and plunge the map into darkness. */
public final class LightsOutTask implements ContainmentTask {
    private static final BlockVector3 TASK_COORDINATES = BlockVector3.at(
        58,
        62,
        -64
    );
    private static final List<BlockVector3> LEVERS = List.of(
        BlockVector3.at(53, 63, -65),
        BlockVector3.at(56, 63, -65),
        BlockVector3.at(59, 63, -65),
        BlockVector3.at(62, 63, -65)
    );
    private static final int BLINDNESS_DURATION_TICKS = 10 * 20;
    private static final int ELEVATOR_TIMER_INCREASE_PERCENT = 20;

    private World mapWorld;
    private ContainmentTaskContext context;

    @Override
    public String id() {
        return "lights-out";
    }

    @Override
    public BlockVector3 coordinates() {
        return TASK_COORDINATES;
    }

    @Override
    public String name() {
        return "Lights Out";
    }

    @Override
    public List<String> description() {
        return List.of(
            "Power all four levers to trigger a 10-second blackout.",
            "Bonus: +20% elevator timer."
        );
    }

    @Override
    public boolean canInteract(Block block) {
        return block.getWorld().equals(mapWorld) &&
            block.getType() == Material.LEVER &&
            LEVERS.contains(blockCoordinates(block));
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        this.context = context;
        mapWorld = context.mapWorld();
        setAllLeversPowered(false);
        player.sendMessage(
            "Task: Lights Out - power all four marked levers."
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        if (allLeversPowered()) {
            triggerBlackout(context);
            return;
        }

        for (BlockVector3 leverCoordinates : LEVERS) {
            Block lever = mapWorld.getBlockAt(
                leverCoordinates.x(),
                leverCoordinates.y(),
                leverCoordinates.z()
            );
            if (isLeverPowered(lever)) continue;

            player.spawnParticle(
                Particle.HAPPY_VILLAGER,
                new Location(
                    mapWorld,
                    leverCoordinates.x() + 0.5,
                    leverCoordinates.y() + 0.7,
                    leverCoordinates.z() + 0.5
                ),
                2,
                0.15,
                0.15,
                0.15,
                0
            );
        }
    }

    @Override
    public void onFailed(Player player) {
        setAllLeversPowered(false);
        context = null;
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        context.increaseElevatorTimerByPercent(
            ELEVATOR_TIMER_INCREASE_PERCENT / 100.0
        );
        this.context = null;
    }

    private void triggerBlackout(ContainmentTaskContext context) {
        // The lamp sweep covers the whole map (~340k blocks). FAWE handles it off
        // the main thread, so completing the task no longer stalls the server.
        World world = mapWorld;
        Bukkit.getScheduler().runTaskAsynchronously(
            SnapshotPvpPlugin.instance,
            () -> {
                try {
                    turnOffMapLamps(world);
                } catch (RuntimeException exception) {
                    SnapshotPvpPlugin.instance.getLogger().log(
                        Level.SEVERE,
                        "Could not turn off containment map lamps for Lights Out",
                        exception
                    );
                }
            }
        );

        BossBar blackoutBossBar = Bukkit.createBossBar(
            "Lights Out!",
            BarColor.RED,
            BarStyle.SOLID
        );
        for (Player player : mapWorld.getPlayers()) {
            blackoutBossBar.addPlayer(player);
        }
        Bukkit.getScheduler().runTaskLater(
            SnapshotPvpPlugin.instance,
            blackoutBossBar::removeAll,
            BLINDNESS_DURATION_TICKS
        );

        for (ContainmentAlignment alignment : List.of(
            ContainmentAlignment.SCIENTIST,
            ContainmentAlignment.THIRD_PARTY
        )) {
            for (Player target : context.playersWithAlignment(alignment)) {
                target.addPotionEffect(
                    new PotionEffect(
                        PotionEffectType.BLINDNESS,
                        BLINDNESS_DURATION_TICKS,
                        0,
                        false,
                        false,
                        true
                    ),
                    true
                );
            }
        }

        context.complete();
    }

    private boolean allLeversPowered() {
        for (BlockVector3 coordinates : LEVERS) {
            if (
                !isLeverPowered(
                    mapWorld.getBlockAt(
                        coordinates.x(),
                        coordinates.y(),
                        coordinates.z()
                    )
                )
            ) {
                return false;
            }
        }
        return true;
    }

    private void setAllLeversPowered(boolean powered) {
        if (mapWorld == null) return;
        for (BlockVector3 coordinates : LEVERS) {
            Block lever = mapWorld.getBlockAt(
                coordinates.x(),
                coordinates.y(),
                coordinates.z()
            );
            if (lever.getType() != Material.LEVER) continue;

            if (!(lever.getBlockData() instanceof Powerable powerable)) {
                throw new IllegalStateException(
                    "Lever at " + coordinates + " has no powerable block data"
                );
            }
            powerable.setPowered(powered);
            lever.setBlockData(powerable, true);
        }
    }

    private boolean isLeverPowered(Block lever) {
        return lever.getBlockData() instanceof Powerable powerable &&
            powerable.isPowered();
    }

    /** FAWE only; safe to run off the main thread. */
    private static void turnOffMapLamps(World world) {
        BlockVector3 min = LaboratoryContainmentMap.WORLD_MIN;
        BlockVector3 max = LaboratoryContainmentMap.WORLD_MAX;
        CuboidRegion region = new CuboidRegion(
            BukkitAdapter.adapt(world),
            min,
            max
        );
        try (
            EditSession editSession = WorldEdit.getInstance()
                .newEditSessionBuilder()
                .world(BukkitAdapter.adapt(world))
                .build()
        ) {
            Mask redstoneLamps = new BlockTypeMask(
                editSession,
                BlockTypes.REDSTONE_LAMP
            );
            Mask litBlocks = new BlockStateMask(
                editSession,
                Map.of("lit", "true"),
                true
            );
            editSession.replaceBlocks(
                region,
                new MaskIntersection(redstoneLamps, litBlocks),
                BlockTypes.REDSTONE_LAMP.getDefaultState()
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                "Could not turn off redstone lamps in the containment map",
                exception
            );
        }
    }

    private BlockVector3 blockCoordinates(Block block) {
        return BlockVector3.at(block.getX(), block.getY(), block.getZ());
    }
}
