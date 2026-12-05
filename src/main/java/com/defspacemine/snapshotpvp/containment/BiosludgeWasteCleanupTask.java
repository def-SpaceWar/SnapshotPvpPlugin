package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

/** Lab task to remove cinnabar waste from the biosludge cleanup area. */
public final class BiosludgeWasteCleanupTask implements ContainmentTask {
    private static final BlockVector3 TASK_COORDINATES = BlockVector3.at(
        74,
        62,
        -67
    );
    private static final BlockVector3 REGION_MIN = BlockVector3.at(
        75,
        62,
        -74
    );
    private static final BlockVector3 REGION_MAX = BlockVector3.at(
        80,
        65,
        -63
    );
    private static final int PARTICLE_INTERVAL_TICKS = 5;
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 10;

    /** Waste blocks still in place; scanned once per assignment instead of every tick. */
    private final Set<BlockVector3> wastePositions = new LinkedHashSet<>();
    private World mapWorld;
    private UUID assignedPlayerId;
    private ContainmentTaskContext context;
    private int ticksUntilParticles;

    @Override
    public String id() {
        return "biosludge-waste-cleanup";
    }

    @Override
    public BlockVector3 coordinates() {
        return TASK_COORDINATES;
    }

    @Override
    public String name() {
        return "Biosludge Waste Cleanup";
    }

    @Override
    public List<String> description() {
        return List.of(
            "Click the cinnabar waste to remove it.",
            "Bonus: -10% elevator timer."
        );
    }

    @Override
    public boolean canInteract(Block block) {
        return block.getWorld().equals(mapWorld) &&
            isInsideWasteRegion(block) &&
            isCinnabarWaste(block.getType());
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        this.context = context;
        mapWorld = context.mapWorld();
        assignedPlayerId = player.getUniqueId();
        ticksUntilParticles = 0;
        scanWasteBlocks();
        player.sendMessage(
            "Task: Biosludge Waste Cleanup - click the cinnabar waste to remove it."
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        if (ticksUntilParticles > 0) {
            ticksUntilParticles--;
            return;
        }
        ticksUntilParticles = PARTICLE_INTERVAL_TICKS - 1;

        // Re-check only the blocks that still held waste.
        wastePositions.removeIf(position ->
            !isCinnabarWaste(
                mapWorld.getType(position.x(), position.y(), position.z())
            )
        );
        if (wastePositions.isEmpty()) {
            context.complete();
            return;
        }
        for (BlockVector3 position : wastePositions) {
            Location indicatorLocation = new Location(
                mapWorld,
                position.x() + 0.5,
                position.y() + 0.5,
                position.z() + 0.5
            );
            player.spawnParticle(
                Particle.HAPPY_VILLAGER,
                indicatorLocation,
                1,
                0.25,
                0.25,
                0.25,
                0
            );
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onWasteInteract(PlayerInteractEvent event) {
        if (
            !event.getPlayer().getUniqueId().equals(assignedPlayerId) ||
            (
                event.getAction() != Action.LEFT_CLICK_BLOCK &&
                event.getAction() != Action.RIGHT_CLICK_BLOCK
            )
        ) {
            return;
        }

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null || !canInteract(clickedBlock)) return;

        event.setCancelled(true);
        clickedBlock.setType(Material.AIR, false);
        wastePositions.remove(
            BlockVector3.at(
                clickedBlock.getX(),
                clickedBlock.getY(),
                clickedBlock.getZ()
            )
        );
        if (wastePositions.isEmpty()) context.complete();
    }

    @Override
    public void onFailed(Player player) {
        if (mapWorld == null) return;

        World sourceWorld = Bukkit.getWorld(
            LaboratoryContainmentMap.SOURCE_WORLD
        );
        if (sourceWorld == null) {
            throw new IllegalStateException(
                "Could not load the source laboratory world to reset biosludge waste"
            );
        }
        if (sourceWorld.equals(mapWorld)) {
            throw new IllegalStateException(
                "Cannot reset biosludge waste from the source laboratory world"
            );
        }

        for (int x = REGION_MIN.x(); x <= REGION_MAX.x(); x++) {
            for (int y = REGION_MIN.y(); y <= REGION_MAX.y(); y++) {
                for (int z = REGION_MIN.z(); z <= REGION_MAX.z(); z++) {
                    Block sourceBlock = sourceWorld.getBlockAt(x, y, z);
                    Block targetBlock = mapWorld.getBlockAt(x, y, z);
                    if (
                        !sourceBlock
                            .getState()
                            .copy(targetBlock.getLocation())
                            .update(true, false)
                    ) {
                        throw new IllegalStateException(
                            "Could not restore biosludge waste block at " +
                                x +
                                ", " +
                                y +
                                ", " +
                                z
                        );
                    }
                }
            }
        }

        assignedPlayerId = null;
        context = null;
        ticksUntilParticles = 0;
        wastePositions.clear();
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        context.reduceElevatorTimerByPercent(
            ELEVATOR_TIMER_REDUCTION_PERCENT / 100.0
        );
    }

    private void scanWasteBlocks() {
        wastePositions.clear();
        if (mapWorld == null) return;

        for (int x = REGION_MIN.x(); x <= REGION_MAX.x(); x++) {
            for (int y = REGION_MIN.y(); y <= REGION_MAX.y(); y++) {
                for (int z = REGION_MIN.z(); z <= REGION_MAX.z(); z++) {
                    if (isCinnabarWaste(mapWorld.getType(x, y, z))) {
                        wastePositions.add(BlockVector3.at(x, y, z));
                    }
                }
            }
        }
    }

    private boolean isInsideWasteRegion(Block block) {
        return block.getX() >= REGION_MIN.x() &&
            block.getX() <= REGION_MAX.x() &&
            block.getY() >= REGION_MIN.y() &&
            block.getY() <= REGION_MAX.y() &&
            block.getZ() >= REGION_MIN.z() &&
            block.getZ() <= REGION_MAX.z();
    }

    private boolean isCinnabarWaste(Material material) {
        return material.name().contains("CINNABAR") &&
            !material.name().endsWith("_WALL");
    }
}
