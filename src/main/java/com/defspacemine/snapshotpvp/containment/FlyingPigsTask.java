package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.Collection;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Lab task requiring the assigned player to eliminate all pigs in the map. */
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
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 10;

    private World mapWorld;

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
        return entity instanceof Pig && entity.getWorld().equals(mapWorld);
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        mapWorld = context.mapWorld();
        player.sendMessage(
            Component.text(
                "Task: " + name() + " - kill every pig in the lab.",
                NamedTextColor.GOLD
            )
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        Collection<Pig> pigs = pigsInMap();
        if (pigs.isEmpty()) {
            context.complete();
            return;
        }

        for (Pig pig : pigs) {
            Location indicatorLocation = pig.getLocation().add(0, 1, 0);
            player.spawnParticle(
                Particle.HAPPY_VILLAGER,
                indicatorLocation,
                2,
                0.3,
                0.3,
                0.3,
                0
            );
        }
    }

    @Override
    public void onFailed(Player player) {
        if (mapWorld != null) resetPigs(mapWorld);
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

    private Collection<Pig> pigsInMap() {
        if (mapWorld == null) return List.of();
        return mapWorld.getEntitiesByClass(Pig.class);
    }

    private void resetPigs(World world) {
        for (Pig pig : world.getEntitiesByClass(Pig.class)) {
            pig.remove();
        }
        for (Entity entity : List.copyOf(world.getEntities())) {
            if (
                entity.getType() == EntityType.LEASH_KNOT &&
                POLES.stream().anyMatch(pole ->
                    entity.getLocation().getBlockX() == pole.x() &&
                    entity.getLocation().getBlockY() == pole.y() &&
                    entity.getLocation().getBlockZ() == pole.z()
                )
            ) {
                entity.remove();
            }
        }

        for (BlockVector3 pole : POLES) {
            Location poleLocation = new Location(
                world,
                pole.x() + 0.5,
                pole.y(),
                pole.z() + 0.5
            );
            Entity leashKnot = world.spawnEntity(
                poleLocation,
                EntityType.LEASH_KNOT
            );
            if (!(leashKnot instanceof LeashHitch)) {
                leashKnot.remove();
                throw new IllegalStateException(
                    "Could not create a leash anchor at " + pole
                );
            }

            Pig pig = world.spawn(
                new Location(
                    world,
                    pole.x() + 0.5,
                    62,
                    pole.z() + 0.5
                ),
                Pig.class
            );
            pig.setPersistent(true);
            if (!pig.setLeashHolder(leashKnot)) {
                pig.remove();
                leashKnot.remove();
                throw new IllegalStateException(
                    "Could not attach a flying pig to the pole at " + pole
                );
            }
        }
    }
}
