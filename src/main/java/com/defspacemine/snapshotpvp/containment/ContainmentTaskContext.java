package com.defspacemine.snapshotpvp.containment;

import java.util.Collection;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Operations scoped to one active task assignment. */
public interface ContainmentTaskContext {
    Player player();

    World mapWorld();

    /** Returns currently eligible players in the given alignment. */
    Collection<Player> playersWithAlignment(ContainmentAlignment alignment);

    /** Resets and returns this task to its source pool. */
    void fail();

    /** Completes this task and removes it from future assignments. */
    void complete();

    /** Removes the given percentage of the remaining elevator timer. */
    void reduceElevatorTimerByPercent(double percentage);

    /** Adds the given percentage of the remaining elevator timer. */
    void increaseElevatorTimerByPercent(double percentage);
}
