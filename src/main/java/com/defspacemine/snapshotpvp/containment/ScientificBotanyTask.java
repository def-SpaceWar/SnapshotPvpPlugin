package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
import org.bukkit.inventory.EquipmentSlot;

/** Lab task to click eight flower pots in a randomized sequence. */
public final class ScientificBotanyTask implements ContainmentTask {
    private static final int POTS_PER_TASK = 8;
    private static final BlockVector3 TASK_COORDINATES = BlockVector3.at(
        25,
        62,
        -69
    );
    private static final List<BlockVector3> POTS = List.of(
        BlockVector3.at(26, 63, -68),
        BlockVector3.at(27, 63, -68),
        BlockVector3.at(28, 63, -68),
        BlockVector3.at(29, 63, -68),
        BlockVector3.at(30, 63, -68),
        BlockVector3.at(19, 63, -68),
        BlockVector3.at(20, 63, -68),
        BlockVector3.at(21, 63, -68),
        BlockVector3.at(22, 63, -68),
        BlockVector3.at(23, 63, -68),
        BlockVector3.at(19, 63, -71),
        BlockVector3.at(20, 63, -71),
        BlockVector3.at(21, 63, -71),
        BlockVector3.at(22, 63, -71),
        BlockVector3.at(23, 63, -71),
        BlockVector3.at(26, 63, -71),
        BlockVector3.at(27, 63, -71),
        BlockVector3.at(28, 63, -71),
        BlockVector3.at(29, 63, -71),
        BlockVector3.at(30, 63, -71)
    );
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 15;

    private final List<BlockVector3> clickOrder = new ArrayList<>();
    private World mapWorld;
    private Player assignedPlayer;
    private ContainmentTaskContext context;
    private int nextPotIndex;

    @Override
    public String id() {
        return "scientific-botany";
    }

    @Override
    public BlockVector3 coordinates() {
        return TASK_COORDINATES;
    }

    @Override
    public String name() {
        return "Scientific Botany";
    }

    @Override
    public List<String> description() {
        return List.of(
            "Click 8 flower pots in the indicated order.",
            "Follow the particles to find the next pot."
        );
    }

    @Override
    public boolean canInteract(Block block) {
        return block.getWorld().equals(mapWorld) &&
            isFlowerPot(block.getType()) &&
            POTS.contains(blockCoordinates(block));
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        this.context = context;
        mapWorld = context.mapWorld();
        assignedPlayer = player;
        nextPotIndex = 0;
        clickOrder.clear();
        clickOrder.addAll(POTS);
        Collections.shuffle(clickOrder);
        clickOrder.subList(POTS_PER_TASK, clickOrder.size()).clear();
        player.sendMessage(
            "Task: Scientific Botany - click 8 flower pots in the particle-indicated order."
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        if (
            !player.getWorld().equals(mapWorld) ||
            nextPotIndex >= clickOrder.size()
        ) {
            return;
        }

        BlockVector3 nextPot = clickOrder.get(nextPotIndex);
        player.spawnParticle(
            Particle.HAPPY_VILLAGER,
            new Location(
                mapWorld,
                nextPot.x() + 0.5,
                nextPot.y() + 0.9,
                nextPot.z() + 0.5
            ),
            3,
            0.15,
            0.15,
            0.15,
            0
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFlowerPotInteract(PlayerInteractEvent event) {
        if (
            !event.getPlayer().equals(assignedPlayer) ||
            event.getHand() != EquipmentSlot.HAND
        ) {
            return;
        }

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null || !canInteract(clickedBlock)) return;

        event.setCancelled(true);
        if (
            event.getAction() != Action.RIGHT_CLICK_BLOCK ||
            nextPotIndex >= clickOrder.size() ||
            !blockCoordinates(clickedBlock).equals(clickOrder.get(nextPotIndex))
        ) {
            return;
        }

        nextPotIndex++;
        if (nextPotIndex == clickOrder.size()) {
            context.complete();
        }
    }

    @Override
    public void onFailed(Player player) {
        assignedPlayer = null;
        context = null;
        nextPotIndex = 0;
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        context.reduceElevatorTimerByPercent(
            ELEVATOR_TIMER_REDUCTION_PERCENT / 100.0
        );
        assignedPlayer = null;
        this.context = null;
    }

    private BlockVector3 blockCoordinates(Block block) {
        return BlockVector3.at(block.getX(), block.getY(), block.getZ());
    }

    private boolean isFlowerPot(Material material) {
        return material == Material.FLOWER_POT ||
            material.name().startsWith("POTTED_");
    }
}
