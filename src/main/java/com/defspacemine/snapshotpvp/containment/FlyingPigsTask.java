package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityUnleashEvent;

/**
 * Lab task: kill the four pigs hanging from the poles.
 *
 * <p>The pigs and their leash knots are spawned for each assignment (the map
 * template no longer contains any) and tracked by UUID, so other pigs in the map,
 * such as an invulnerable Passive Experiment chamber pig, never count toward or
 * block the task.
 */
public final class FlyingPigsTask implements ContainmentTask {
    private static final BlockVector3 TASK_COORDINATES = BlockVector3.at(
        72,
        62,
        -52
    );
    private static final List<BlockVector3> POLES = List.of(
        BlockVector3.at(73, 70, -56),
        BlockVector3.at(73, 70, -53),
        BlockVector3.at(73, 70, -50),
        BlockVector3.at(73, 70, -47)
    );
    private static final int PIG_SPAWN_Y = 62;
    private static final int CHECK_INTERVAL_TICKS = 5;
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 10;

    private final Set<UUID> pigIds = new HashSet<>();
    private final Set<UUID> knotIds = new HashSet<>();
    private World mapWorld;
    private int ticksUntilCheck;

    @Override
    public String id() {
        return "flying-pigs";
    }

    @Override
    public BlockVector3 coordinates() {
        return TASK_COORDINATES;
    }

    @Override
    public String name() {
        return "Abort Operation: Flying Pigs";
    }

    @Override
    public List<String> description() {
        return List.of(
            "Kill every pig in the lab.",
            "Bonus: -10% elevator timer."
        );
    }

    @Override
    public boolean canInteract(Entity entity) {
        return entity instanceof Pig && pigIds.contains(entity.getUniqueId());
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        mapWorld = context.mapWorld();
        removeTaskEntities();
        spawnPigs();
        ticksUntilCheck = 0;
        player.sendMessage(
            Component.text(
                "Task: " + name() + " - kill every pig in the lab.",
                NamedTextColor.GOLD
            )
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        if (ticksUntilCheck > 0) {
            ticksUntilCheck--;
            return;
        }
        ticksUntilCheck = CHECK_INTERVAL_TICKS - 1;

        List<Pig> pigs = livingPigs();
        if (pigs.isEmpty()) {
            context.complete();
            return;
        }
        for (Pig pig : pigs) {
            player.spawnParticle(
                Particle.HAPPY_VILLAGER,
                pig.getLocation().add(0, 1, 0),
                2,
                0.3,
                0.3,
                0.3,
                0
            );
        }
    }

    /** Task pigs leave nothing behind: no porkchops, no experience. */
    @EventHandler
    public void onPigDeath(EntityDeathEvent event) {
        if (!pigIds.contains(event.getEntity().getUniqueId())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    /** Task pigs never drop their lead when they die or their knot is removed. */
    @EventHandler
    public void onPigUnleash(EntityUnleashEvent event) {
        if (pigIds.contains(event.getEntity().getUniqueId())) {
            event.setDropLeash(false);
        }
    }

    @Override
    public void onFailed(Player player) {
        removeTaskEntities();
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        try {
            context.reduceElevatorTimerByPercent(
                ELEVATOR_TIMER_REDUCTION_PERCENT / 100.0
            );
        } finally {
            removeTaskEntities();
        }
    }

    @Override
    public void onDestroy() {
        removeTaskEntities();
    }

    private List<Pig> livingPigs() {
        List<Pig> pigs = new ArrayList<>(pigIds.size());
        for (UUID pigId : pigIds) {
            if (
                Bukkit.getEntity(pigId) instanceof Pig pig &&
                pig.isValid() &&
                !pig.isDead()
            ) {
                pigs.add(pig);
            }
        }
        return pigs;
    }

    private void spawnPigs() {
        for (BlockVector3 pole : POLES) {
            Location poleLocation = new Location(
                mapWorld,
                pole.x() + 0.5,
                pole.y(),
                pole.z() + 0.5
            );
            Entity leashKnot = mapWorld.spawnEntity(
                poleLocation,
                EntityType.LEASH_KNOT
            );
            if (!(leashKnot instanceof LeashHitch)) {
                leashKnot.remove();
                removeTaskEntities();
                throw new IllegalStateException(
                    "Could not create a leash anchor at " + pole
                );
            }
            knotIds.add(leashKnot.getUniqueId());

            Pig pig = mapWorld.spawn(
                new Location(
                    mapWorld,
                    pole.x() + 0.5,
                    PIG_SPAWN_Y,
                    pole.z() + 0.5
                ),
                Pig.class
            );
            pig.setPersistent(true);
            pigIds.add(pig.getUniqueId());
            if (!pig.setLeashHolder(leashKnot)) {
                removeTaskEntities();
                throw new IllegalStateException(
                    "Could not attach a flying pig to the pole at " + pole
                );
            }
        }
    }

    private void removeTaskEntities() {
        // Pigs first, so removing a knot never leaves a leashed pig behind.
        for (UUID pigId : pigIds) {
            Entity pig = Bukkit.getEntity(pigId);
            if (pig != null) pig.remove();
        }
        for (UUID knotId : knotIds) {
            Entity knot = Bukkit.getEntity(knotId);
            if (knot != null) knot.remove();
        }
        pigIds.clear();
        knotIds.clear();
    }
}
